package app.folio.email;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmailSettingsService {

    /** Loose on purpose: an @, something either side, and a dot in the domain. The SMTP server decides the rest. */
    private static final String ADDRESS = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    private final EmailSettingsRepository repository;

    public EmailSettingsService(EmailSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public EmailSettings get() {
        return load();
    }

    /** Saves the settings; a blank recipient clears it, and the email can't be switched on without one. */
    @Transactional
    public EmailSettings update(boolean enabled, String recipient, LocalTime sendTime) {
        String address = recipient == null || recipient.isBlank() ? null : recipient.trim();
        if (address != null && (address.length() > 320 || !address.matches(ADDRESS))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That doesn't look like an email address.");
        }
        if (enabled && address == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a recipient to turn the daily email on.");
        }
        if (sendTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a send time.");
        }
        EmailSettings settings = load();
        settings.update(enabled, address, sendTime.withSecond(0).withNano(0));
        return settings;
    }

    @Transactional
    public void recordSent(LocalDate day, Instant at) {
        load().recordSent(day, at);
    }

    @Transactional
    public void recordFailure(Instant at, String error) {
        load().recordFailure(at, error);
    }

    private EmailSettings load() {
        return repository.findById(EmailSettings.ID)
                .orElseThrow(() -> new IllegalStateException("email_settings row is missing"));
    }
}
