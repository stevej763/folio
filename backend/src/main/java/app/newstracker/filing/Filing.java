package app.newstracker.filing;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A regulatory announcement (RNS), registry filing (Companies House) or SEC filing. */
@Entity
@Table(name = "filing")
public class Filing {

    public enum Source {
        FCA_NSM,
        COMPANIES_HOUSE,
        SEC
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long companyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source;

    @Column(nullable = false)
    private String externalId;

    @Column(nullable = false)
    private String type;

    private String category;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String url;

    @Column(nullable = false)
    private Instant filedAt;

    /** Routine items (buyback notices, voting-rights totals, ...) kept off the ticker. */
    @Column(nullable = false)
    private boolean noisy;

    protected Filing() {
    }

    public Filing(Long companyId, Source source, String externalId, String type, String category, String title,
                  String url, Instant filedAt, boolean noisy) {
        this.companyId = companyId;
        this.source = source;
        this.externalId = externalId;
        this.type = type;
        this.category = category;
        this.title = title;
        this.url = url;
        this.filedAt = filedAt;
        this.noisy = noisy;
    }

    public Long getId() {
        return id;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public Source getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getUrl() {
        return url;
    }

    public Instant getFiledAt() {
        return filedAt;
    }

    public boolean isNoisy() {
        return noisy;
    }
}
