package app.newstracker.watchlist;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import app.newstracker.company.Company;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "watchlist_item")
public class WatchlistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, unique = true)
    private Company company;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WatchlistStatus status;

    @Column(precision = 20, scale = 6)
    private BigDecimal shares;

    /** Average price paid per share, in {@link #costBasisCurrency} (GBX for pence). */
    @Column(precision = 20, scale = 6)
    private BigDecimal costBasis;

    private String costBasisCurrency;

    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WatchlistSource source = WatchlistSource.MANUAL;

    /** When the Trading 212 sync last wrote this row. */
    private Instant syncedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant addedAt;

    protected WatchlistItem() {
    }

    public WatchlistItem(Company company) {
        this.company = company;
    }

    public void update(WatchlistStatus status, BigDecimal shares, BigDecimal costBasis, String costBasisCurrency,
                       String notes) {
        this.status = status;
        this.shares = shares;
        this.costBasis = costBasis;
        this.costBasisCurrency = costBasis == null ? null : costBasisCurrency;
        this.notes = notes;
    }

    /** Sets the holding from Trading 212, which then owns the shares and cost. Notes are kept. */
    public void syncHolding(BigDecimal shares, BigDecimal costBasis, String costBasisCurrency, Instant at) {
        this.status = WatchlistStatus.OWNED;
        this.source = WatchlistSource.TRADING212;
        this.shares = shares;
        this.costBasis = costBasis;
        this.costBasisCurrency = costBasis == null ? null : costBasisCurrency;
        this.syncedAt = at;
    }

    /** The position was sold: keep tracking the company, as a manual WATCHING row. */
    public void revertToWatching(Instant at) {
        this.status = WatchlistStatus.WATCHING;
        this.source = WatchlistSource.MANUAL;
        this.shares = null;
        this.costBasis = null;
        this.costBasisCurrency = null;
        this.syncedAt = at;
    }

    public WatchlistSource getSource() {
        return source;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public WatchlistStatus getStatus() {
        return status;
    }

    public BigDecimal getShares() {
        return shares;
    }

    public BigDecimal getCostBasis() {
        return costBasis;
    }

    public String getCostBasisCurrency() {
        return costBasisCurrency;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getAddedAt() {
        return addedAt;
    }
}
