package app.folio.email;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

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

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/** Sends the daily summary: on schedule (once per weekday) and on demand from the Account page. */
@Service
public class DailyEmailService {

    private static final Logger log = LoggerFactory.getLogger(DailyEmailService.class);

    /** How long after the send time a late start (e.g. after a restart) still sends that day's email. */
    static final Duration WINDOW = Duration.ofHours(4);
    /** How long to wait before trying again after a failed send. */
    static final Duration RETRY_AFTER = Duration.ofMinutes(15);

    private final EmailSettingsService settings;
    private final DailySummaryService summaries;
    private final MailConfiguration mail;
    private final AuthProperties auth;
    private final TradingCalendar calendar;
    private final Clock clock = Clock.systemUTC();

    public DailyEmailService(EmailSettingsService settings, DailySummaryService summaries, MailConfiguration mail,
                             AuthProperties auth, TradingCalendar calendar) {
        this.settings = settings;
        this.summaries = summaries;
        this.mail = mail;
        this.auth = auth;
        this.calendar = calendar;
    }

    /** Sends today's email if it is due; called every minute by the scheduler. None on bank holidays. */
    public void sendIfDue() {
        Instant now = clock.instant();
        EmailSettings s = settings.get();
        if (!mail.isConfigured() || !isDue(s, LocalDateTime.ofInstant(now, PortfolioSnapshotService.LONDON), now)) {
            return;
        }
        LocalDate today = LocalDate.ofInstant(now, PortfolioSnapshotService.LONDON);
        if (calendar.isHoliday(today)) {
            return;
        }
        try {
            send(today, s.getRecipient());
            settings.recordSent(EmailKind.DAILY, today, now);
            log.info("Sent the daily email for {}", today);
        } catch (RuntimeException e) {
            log.warn("Daily email failed: {}", e.getMessage());
            settings.recordFailure(EmailKind.DAILY, now, message(e));
        }
    }

    /** Sends today's email to the saved recipient straight away. It doesn't count as the day's email. */
    public void sendTest() {
        if (!mail.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email isn't set up: add SMTP_HOST to .env.");
        }
        String recipient = settings.get().getRecipient();
        if (recipient == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Save a recipient first.");
        }
        try {
            send(LocalDate.now(clock.withZone(PortfolioSnapshotService.LONDON)), recipient);
        } catch (NoSnapshots e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Test email failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Couldn't send: " + message(e));
        }
    }

    /** Today's email as it would be sent, without sending it. {@code from} and {@code to} may be null. */
    public record Preview(String subject, String from, String to, String html, String text) {
    }

    /** Today's email, for the Account page's preview. Works without SMTP; 409 when there are no snapshots. */
    public Preview preview() {
        LocalDate today = LocalDate.now(clock.withZone(PortfolioSnapshotService.LONDON));
        DailySummary summary = summaries.summary(today)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, new NoSnapshots().getMessage()));
        Email email = compose(summary);
        return new Preview(email.subject(), mail.from(), settings.get().getRecipient(), email.html(), email.text());
    }

    private Email compose(DailySummary summary) {
        return DailySummaryRenderer.render(summary, auth.username(), mail.appUrl());
    }

    /**
     * Due on a weekday once the send time has passed, until {@link #WINDOW} after it, if not sent yet today
     * and no attempt failed in the last {@link #RETRY_AFTER}.
     */
    static boolean isDue(EmailSettings s, LocalDateTime nowLondon, Instant now) {
        if (!s.isEnabled() || s.getRecipient() == null) {
            return false;
        }
        DayOfWeek day = nowLondon.getDayOfWeek();
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return false;
        }
        LocalDateTime sendAt = nowLondon.toLocalDate().atTime(s.getSendTime());
        if (nowLondon.isBefore(sendAt) || !nowLondon.isBefore(sendAt.plus(WINDOW))) {
            return false;
        }
        if (nowLondon.toLocalDate().equals(s.getLastSentOn())) {
            return false;
        }
        return s.getLastAttemptAt() == null || !now.isBefore(s.getLastAttemptAt().plus(RETRY_AFTER));
    }

    private void send(LocalDate today, String recipient) {
        DailySummary summary = summaries.summary(today).orElseThrow(NoSnapshots::new);
        Email email = compose(summary);
        JavaMailSender sender = mail.sender().orElseThrow();
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mail.from(), "Folio");
            helper.setTo(recipient);
            helper.setSubject(email.subject());
            helper.setText(email.text(), email.html());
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
