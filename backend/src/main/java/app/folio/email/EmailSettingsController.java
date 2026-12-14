package app.folio.email;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings/email")
public class EmailSettingsController {

    private final EmailSettingsService settings;
    private final MailConfiguration mail;
    private final DailyEmailService email;

    public EmailSettingsController(EmailSettingsService settings, MailConfiguration mail, DailyEmailService email) {
        this.settings = settings;
        this.mail = mail;
        this.email = email;
    }

    /**
     * The daily email's settings. {@code mailConfigured} is false until SMTP is set up in .env; {@code from}
     * is the sender address, for the "add it to your contacts" hint.
     */
    public record EmailSettingsDto(boolean enabled, String recipient, @JsonFormat(pattern = "HH:mm") LocalTime sendTime, boolean mailConfigured,
                                   String from, LocalDate lastSentOn, Instant lastAttemptAt, String lastError) {
    }

    public record EmailSettingsUpdate(boolean enabled, String recipient,
                                      @JsonFormat(pattern = "HH:mm") LocalTime sendTime) {
    }

    @GetMapping
    public EmailSettingsDto get() {
        return dto(settings.get());
    }

    @PutMapping
    public EmailSettingsDto update(@RequestBody EmailSettingsUpdate update) {
        return dto(settings.update(update.enabled(), update.recipient(), update.sendTime()));
    }

    /** Sends today's summary to the saved recipient now; 409 when email or the recipient isn't set up. */
    @PostMapping("/test")
    public ResponseEntity<Void> sendTest() {
        email.sendTest();
        return ResponseEntity.noContent().build();
    }

    /** Today's email as it would be sent (subject, addresses, HTML and text), without sending it. */
    @GetMapping("/preview")
    public DailyEmailService.Preview preview() {
        return email.preview();
    }

    private EmailSettingsDto dto(EmailSettings s) {
        return new EmailSettingsDto(s.isEnabled(), s.getRecipient(), s.getSendTime(), mail.isConfigured(),
                mail.from(), s.getLastSentOn(), s.getLastAttemptAt(), s.getLastError());
    }
}
