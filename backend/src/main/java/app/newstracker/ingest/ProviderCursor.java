package app.newstracker.ingest;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Polling state for one provider and company, so each run fetches only what is new. */
@Entity
@Table(name = "provider_cursor")
public class ProviderCursor {

    private static final int MAX_ERROR_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String provider;

    private Long companyId;

    private Instant lastFetchedAt;
    private Instant lastSuccessAt;
    private String lastError;

    protected ProviderCursor() {
    }

    public ProviderCursor(String provider, Long companyId) {
        this.provider = provider;
        this.companyId = companyId;
    }

    public void recordSuccess(Instant at) {
        lastFetchedAt = at;
        lastSuccessAt = at;
        lastError = null;
    }

    public void recordFailure(Instant at, String error) {
        lastFetchedAt = at;
        lastError = error == null ? "unknown error"
                : error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error;
    }

    public String getProvider() {
        return provider;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public Instant getLastFetchedAt() {
        return lastFetchedAt;
    }

    public Instant getLastSuccessAt() {
        return lastSuccessAt;
    }

    public String getLastError() {
        return lastError;
    }
}
