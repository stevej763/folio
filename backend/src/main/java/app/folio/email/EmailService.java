package app.folio.email;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import app.folio.calendar.TradingCalendar;
import app.folio.email.DailySummaryRenderer.Email;
import app.folio.history.PortfolioSnapshotService;
import app.folio.security.AuthProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Sends the emails: the daily summary on trading-day mornings, and the weekly, monthly and yearly round-ups on
 * Saturdays, the 1st and 1 January, all at the saved send time. Also sends tests and builds previews on
 * demand from the Account page.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    /** How long after the send time a late start (e.g. after a restart) still sends that day's email. */
    static final Duration WINDOW = Duration.ofHours(4);
    /** How long to wait before trying again after a failed send. */
    static final Duration RETRY_AFTER = Duration.ofMinutes(15);

    private final EmailSettingsService settings;
    private final DailySummaryService daily;
    private final PeriodSummaryService periods;
    private final MailConfiguration mail;
    private final AuthProperties auth;
    private final TradingCalendar calendar;
    private final MeterRegistry registry;
    private final WhatHappenedService whatHappened;
    private final AtomicBoolean sending = new AtomicBoolean();
    private final Clock clock = Clock.systemUTC();

    public EmailService(EmailSettingsService settings, DailySummaryService daily, PeriodSummaryService periods,
                        MailConfiguration mail, AuthProperties auth, TradingCalendar calendar,
                        MeterRegistry registry, WhatHappenedService whatHappened) {
        this.settings = settings;
        this.daily = daily;
        this.periods = periods;
        this.mail = mail;
        this.auth = auth;
        this.calendar = calendar;
        this.registry = registry;
        this.whatHappened = whatHappened;
        for (EmailKind kind : EmailKind.values()) {
            sends(kind, "sent");
            sends(kind, "failed");
        }
    }

    /** Scheduled sends by outcome; test sends aren't counted. */
    private Counter sends(EmailKind kind, String outcome) {
        return registry.counter("folio.email.sends", "kind", kind.label(), "outcome", outcome);
    }

    /**
     * Sends each email that is due; called every minute by the scheduler. The daily email skips bank holidays;
     * the round-ups don't, as they cover a whole period. Each kind succeeds or fails on its own.
     */
    public void sendIfDue() {
        // With virtual threads the next minute's tick can start while this one still waits on Claude or SMTP,
        // and would send the same email again.
        if (!mail.isConfigured() || !sending.compareAndSet(false, true)) {
            return;
        }
        try {
            sendDue();
        } finally {
            sending.set(false);
        }
    }

    private void sendDue() {
        Instant now = clock.instant();
        LocalDateTime london = LocalDateTime.ofInstant(now, PortfolioSnapshotService.LONDON);
        LocalDate today = london.toLocalDate();
        EmailSettings s = settings.get();
        if (isDue(s, london, now) && !calendar.isHoliday(today)) {
            attempt(EmailKind.DAILY, today, s.getRecipient(), now);
        }
        for (EmailRoundup r : settings.roundups()) {
            if (isDue(r.getKind(), r.isEnabled(), s.getRecipient(), s.getSendTime(), r.getLastSentOn(),
                    r.getLastAttemptAt(), london, now)) {
                attempt(r.getKind(), today, s.getRecipient(), now);
            }
        }
    }

    void attempt(EmailKind kind, LocalDate today, String recipient, Instant now) {
        try {
            send(kind, today, recipient);
            settings.recordSent(kind, today, now);
            sends(kind, "sent").increment();
            log.info("Sent the {} email for {}", kind.label(), today);
        } catch (RuntimeException e) {
            log.warn("The {} email failed: {}", kind.label(), e.getMessage());
            settings.recordFailure(kind, now, message(e));
            sends(kind, "failed").increment();
        }
    }

    /** Sends today's email of {@code kind} to the saved recipient now. It doesn't count as the scheduled one. */
    public void sendTest(EmailKind kind) {
        if (!mail.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email isn't set up: add SMTP_HOST to .env.");
        }
        String recipient = settings.get().getRecipient();
        if (recipient == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Save a recipient first.");
        }
        try {
            send(kind, today(), recipient);
        } catch (NoSnapshots e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Test {} email failed: {}", kind.label(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Couldn't send: " + message(e));
        }
    }

    /** An email as it would be sent, without sending it. {@code from} and {@code to} may be null. */
    public record Preview(String subject, String from, String to, String html, String text) {
    }

    /** Today's email of {@code kind}, for the Account page's preview. Works without SMTP; 409 without snapshots. */
    public Preview preview(EmailKind kind) {
        Email email;
        try {
            email = compose(kind, today());
        } catch (NoSnapshots e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        return new Preview(email.subject(), mail.from(), settings.get().getRecipient(),
                EmailLogo.embed(email.html()), email.text());
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(PortfolioSnapshotService.LONDON));
    }

    private Email compose(EmailKind kind, LocalDate today) {
        if (kind == EmailKind.DAILY) {
            DailySummary summary = daily.summary(today).orElseThrow(NoSnapshots::new);
            return DailySummaryRenderer.render(summary, auth.username(), mail.appUrl(),
                    whatHappened(kind, summary.asOf(), today));
        }
        PeriodSummary summary = periods.summary(kind, today).orElseThrow(NoSnapshots::new);
        return RoundupRenderer.render(summary, auth.username(), mail.appUrl(),
                whatHappened(kind, summary.period().start(), summary.period().end()));
    }

    /** The AI paragraph, or null when it's switched off, the email is the yearly one or there's none to show. */
    private String whatHappened(EmailKind kind, LocalDate first, LocalDate last) {
        if (kind == EmailKind.YEARLY || !settings.get().isWhatHappened()) {
            return null;
        }
        return whatHappened.paragraph(kind, first, last).orElse(null);
    }

    /** Whether the daily email is due: see {@link #isDue(EmailKind, boolean, String, LocalTime, LocalDate, Instant, LocalDateTime, Instant)}. */
    static boolean isDue(EmailSettings s, LocalDateTime nowLondon, Instant now) {
        return isDue(EmailKind.DAILY, s.isEnabled(), s.getRecipient(), s.getSendTime(), s.getLastSentOn(),
                s.getLastAttemptAt(), nowLondon, now);
    }

    /**
     * Due on the kind's day once the send time has passed, until {@link #WINDOW} after it, if not sent yet that
     * day and no attempt failed in the last {@link #RETRY_AFTER}.
     */
    static boolean isDue(EmailKind kind, boolean enabled, String recipient, LocalTime sendTime, LocalDate lastSentOn,
                         Instant lastAttemptAt, LocalDateTime nowLondon, Instant now) {
        if (!enabled || recipient == null || !kind.sendsOn(nowLondon.toLocalDate())) {
            return false;
        }
        LocalDateTime sendAt = nowLondon.toLocalDate().atTime(sendTime);
        if (nowLondon.isBefore(sendAt) || !nowLondon.isBefore(sendAt.plus(WINDOW))) {
            return false;
        }
        if (nowLondon.toLocalDate().equals(lastSentOn)) {
            return false;
        }
        return lastAttemptAt == null || !now.isBefore(lastAttemptAt.plus(RETRY_AFTER));
    }

    private void send(EmailKind kind, LocalDate today, String recipient) {
        Email email = compose(kind, today);
        JavaMailSender sender = mail.sender().orElseThrow();
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mail.from(), "Folio");
            helper.setTo(recipient);
            helper.setSubject(email.subject());
            helper.setText(email.text(), email.html());
            // After setText: some clients show an inline part that comes first as an attachment.
            helper.addInline(EmailLogo.CONTENT_ID, EmailLogo.IMAGE, EmailLogo.CONTENT_TYPE);
            sender.send(message);
        } catch (MessagingException | java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /** The innermost cause's message: for an SMTP failure that's the server's reply, which says what's wrong. */
    private static String message(RuntimeException e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String text = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    static final class NoSnapshots extends RuntimeException {
        NoSnapshots() {
            super("There are no portfolio snapshots yet: the first is taken just after midnight.");
        }
    }
}
