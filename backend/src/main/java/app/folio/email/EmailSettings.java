package app.folio.email;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The daily email's settings: a single row (id 1), seeded by the migration. */
@Entity
@Table(name = "email_settings")
public class EmailSettings {

    static final short ID = 1;

    @Id
    private Short id;

    @Column(nullable = false)
    private boolean enabled;

    private String recipient;

    @Column(nullable = false)
    private LocalTime sendTime;

    /** The London date the scheduled email last went out; test sends don't set it. */
    private LocalDate lastSentOn;

    private Instant lastAttemptAt;

    private String lastError;

    /** Whether the emails (not the yearly one) carry an AI "What happened" paragraph. */
    @Column(nullable = false)
    private boolean whatHappened;

    protected EmailSettings() {
    }

    /** For tests. */
    EmailSettings(boolean enabled, String recipient, LocalTime sendTime, LocalDate lastSentOn, Instant lastAttemptAt) {
        this.id = ID;
        this.enabled = enabled;
        this.recipient = recipient;
        this.sendTime = sendTime;
        this.lastSentOn = lastSentOn;
        this.lastAttemptAt = lastAttemptAt;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getRecipient() {
        return recipient;
    }

    public LocalTime getSendTime() {
        return sendTime;
    }

    public LocalDate getLastSentOn() {
        return lastSentOn;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public String getLastError() {
        return lastError;
    }

    public boolean isWhatHappened() {
        return whatHappened;
    }

    void setWhatHappened(boolean whatHappened) {
        this.whatHappened = whatHappened;
    }

    void update(boolean enabled, String recipient, LocalTime sendTime) {
        this.enabled = enabled;
        this.recipient = recipient;
        this.sendTime = sendTime;
    }

    void recordSent(LocalDate day, Instant at) {
        this.lastSentOn = day;
        this.lastAttemptAt = at;
        this.lastError = null;
    }

    void recordFailure(Instant at, String error) {
        this.lastAttemptAt = at;
        this.lastError = error;
    }
}
