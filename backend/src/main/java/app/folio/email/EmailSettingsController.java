package app.folio.email;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonFormat;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.folio.summary.ClaudeClient;

@RestController
@RequestMapping("/api/settings/email")
public class EmailSettingsController {

    private final EmailSettingsService settings;
    private final MailConfiguration mail;
    private final EmailService email;
    private final ClaudeClient claude;

    public EmailSettingsController(EmailSettingsService settings, MailConfiguration mail, EmailService email,
                                   ClaudeClient claude) {
        this.settings = settings;
        this.mail = mail;
        this.email = email;
        this.claude = claude;
    }

    /**
     * The email settings. {@code enabled} and the {@code last*} fields are the daily email's; each round-up
     * has its own in {@code roundups}. {@code mailConfigured} is false until SMTP is set up in .env;
     * {@code from} is the sender address, for the "add it to your contacts" hint. {@code whatHappened} adds the
     * AI paragraph to the emails, which needs {@code aiAvailable} (a Claude API key).
     */
    public record EmailSettingsDto(boolean enabled, String recipient, @JsonFormat(pattern = "HH:mm") LocalTime sendTime, boolean mailConfigured,
                                   String from, LocalDate lastSentOn, Instant lastAttemptAt, String lastError,
                                   List<RoundupDto> roundups, boolean whatHappened, boolean aiAvailable) {
    }

    /** A round-up email's switch and last send. */
    public record RoundupDto(EmailKind kind, boolean enabled, LocalDate lastSentOn, Instant lastAttemptAt,
                             String lastError) {
    }

    /**
     * {@code roundups} switches round-ups on or off by kind; it may be left out, or name only some.
     * {@code whatHappened} may be left out too.
     */
    public record EmailSettingsUpdate(boolean enabled, String recipient,
                                      @JsonFormat(pattern = "HH:mm") LocalTime sendTime,
                                      Map<EmailKind, Boolean> roundups, Boolean whatHappened) {
    }

    @GetMapping
    public EmailSettingsDto get() {
        return dto(settings.get());
    }

    @PutMapping
    public EmailSettingsDto update(@RequestBody EmailSettingsUpdate update) {
        return dto(settings.update(update.enabled(), update.recipient(), update.sendTime(), update.roundups(),
                update.whatHappened()));
    }

    /**
     * Sends today's email of {@code kind} (daily, weekly, monthly or yearly; daily by default) to the saved
     * recipient now; 409 when email or the recipient isn't set up.
     */
    @PostMapping("/test")
    public ResponseEntity<Void> sendTest(@RequestParam(required = false) String kind) {
        email.sendTest(kind(kind));
        return ResponseEntity.noContent().build();
    }

    /** Today's email of {@code kind} as it would be sent (subject, addresses, HTML and text), without sending it. */
    @GetMapping("/preview")
    public EmailService.Preview preview(@RequestParam(required = false) String kind) {
        return email.preview(kind(kind));
    }

    private static EmailKind kind(String value) {
        try {
            return EmailKind.parse(value);
        } catch (IllegalArgumentException e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Unknown email: " + value);
        }
    }

    private EmailSettingsDto dto(EmailSettings s) {
        return new EmailSettingsDto(s.isEnabled(), s.getRecipient(), s.getSendTime(), mail.isConfigured(),
                mail.from(), s.getLastSentOn(), s.getLastAttemptAt(), s.getLastError(),
                settings.roundups().stream().map(r -> new RoundupDto(r.getKind(), r.isEnabled(), r.getLastSentOn(),
                        r.getLastAttemptAt(), r.getLastError())).toList(), s.isWhatHappened(), claude.configured());
    }
}
