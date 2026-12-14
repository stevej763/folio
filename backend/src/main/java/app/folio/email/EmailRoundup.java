package app.folio.email;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One round-up email's switch and send record (weekly, monthly or yearly), seeded by the migration. */
@Entity
@Table(name = "email_roundup")
public class EmailRoundup {

    @Id
    @Enumerated(EnumType.STRING)
    private EmailKind kind;

    @Column(nullable = false)
    private boolean enabled;

    /** The London date this round-up last went out on schedule; test sends don't set it. */
    private LocalDate lastSentOn;

    private Instant lastAttemptAt;

    private String lastError;

    protected EmailRoundup() {
    }

    /** For tests. */
    EmailRoundup(EmailKind kind, boolean enabled, LocalDate lastSentOn, Instant lastAttemptAt) {
        this.kind = kind;
        this.enabled = enabled;
        this.lastSentOn = lastSentOn;
        this.lastAttemptAt = lastAttemptAt;
    }

    public EmailKind getKind() {
        return kind;
    }

    public boolean isEnabled() {
        return enabled;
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

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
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
