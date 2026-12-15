package app.folio.email;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmailSettingsService {

    /** Loose on purpose: an @, something either side, and a dot in the domain. The SMTP server decides the rest. */
    private static final String ADDRESS = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    private final EmailSettingsRepository repository;
    private final EmailRoundupRepository roundups;

    public EmailSettingsService(EmailSettingsRepository repository, EmailRoundupRepository roundups) {
        this.repository = repository;
        this.roundups = roundups;
    }

    @Transactional(readOnly = true)
    public EmailSettings get() {
        return load();
    }

    /** The weekly, monthly and yearly round-ups, in that order. */
    @Transactional(readOnly = true)
    public List<EmailRoundup> roundups() {
        return roundups.findAll().stream().sorted(Comparator.comparing(EmailRoundup::getKind)).toList();
    }

    @Transactional(readOnly = true)
    public EmailRoundup roundup(EmailKind kind) {
        return loadRoundup(kind);
    }

    /**
     * Saves the settings; a blank recipient clears it, and no email can be switched on without one.
     * {@code roundupsEnabled} switches round-ups on or off; kinds it leaves out keep their setting, as does
     * {@code whatHappened} when null.
     */
    @Transactional
    public EmailSettings update(boolean enabled, String recipient, LocalTime sendTime,
                                Map<EmailKind, Boolean> roundupsEnabled, Boolean whatHappened) {
        String address = recipient == null || recipient.isBlank() ? null : recipient.trim();
        if (address != null && (address.length() > 320 || !address.matches(ADDRESS))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That doesn't look like an email address.");
        }
        Map<EmailKind, Boolean> changes = roundupsEnabled == null ? Map.of() : roundupsEnabled;
        if (changes.containsKey(EmailKind.DAILY)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The daily email is switched by 'enabled'.");
        }
        boolean anyRoundup = roundups().stream()
                .anyMatch(r -> Boolean.TRUE.equals(changes.getOrDefault(r.getKind(), r.isEnabled())));
        if ((enabled || anyRoundup) && address == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a recipient to turn the emails on.");
        }
        if (sendTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a send time.");
        }
        EmailSettings settings = load();
        settings.update(enabled, address, sendTime.withSecond(0).withNano(0));
        if (whatHappened != null) {
            settings.setWhatHappened(whatHappened);
        }
        changes.forEach((kind, on) -> {
            if (on != null) {
                loadRoundup(kind).setEnabled(on);
            }
        });
        return settings;
    }

    /** Records a scheduled send: the daily email's in the settings row, a round-up's in its own. */
    @Transactional
    public void recordSent(EmailKind kind, LocalDate day, Instant at) {
        if (kind == EmailKind.DAILY) {
            load().recordSent(day, at);
        } else {
            loadRoundup(kind).recordSent(day, at);
        }
    }

    @Transactional
    public void recordFailure(EmailKind kind, Instant at, String error) {
        if (kind == EmailKind.DAILY) {
            load().recordFailure(at, error);
        } else {
            loadRoundup(kind).recordFailure(at, error);
        }
    }

    private EmailRoundup loadRoundup(EmailKind kind) {
        return roundups.findById(kind)
                .orElseThrow(() -> new IllegalStateException("email_roundup row " + kind + " is missing"));
    }

    private EmailSettings load() {
        return repository.findById(EmailSettings.ID)
                .orElseThrow(() -> new IllegalStateException("email_settings row is missing"));
    }
}
