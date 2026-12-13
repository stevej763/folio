package app.newstracker.trading212;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An open position in one Trading 212 account, as of the last successful sync. */
@Entity
@Table(name = "broker_position")
public class BrokerPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BrokerAccount account;

    @Column(nullable = false)
    private String brokerTicker;

    private Long companyId;

    @Column(nullable = false, precision = 24, scale = 10)
    private BigDecimal quantity;

    @Column(precision = 24, scale = 10)
    private BigDecimal quantityInPies;

    @Column(precision = 24, scale = 10)
    private BigDecimal averagePrice;

    @Column(precision = 24, scale = 10)
    private BigDecimal currentPrice;

    private String priceCurrency;
    private String walletCurrency;

    @Column(precision = 20, scale = 2)
    private BigDecimal walletValue;

    @Column(precision = 20, scale = 2)
    private BigDecimal walletCost;

    @Column(precision = 20, scale = 2)
    private BigDecimal walletUnrealised;

    @Column(precision = 20, scale = 2)
    private BigDecimal walletFxImpact;

    private Instant openedAt;

    @Column(nullable = false)
    private Instant syncedAt;

    protected BrokerPosition() {
    }

    public BrokerPosition(BrokerAccount account, String brokerTicker, Long companyId, BigDecimal quantity,
                          BigDecimal quantityInPies, BigDecimal averagePrice, BigDecimal currentPrice,
                          String priceCurrency, String walletCurrency, BigDecimal walletValue, BigDecimal walletCost,
                          BigDecimal walletUnrealised, BigDecimal walletFxImpact, Instant openedAt, Instant syncedAt) {
        this.account = account;
        this.brokerTicker = brokerTicker;
        this.companyId = companyId;
        this.quantity = quantity;
        this.quantityInPies = quantityInPies;
        this.averagePrice = averagePrice;
        this.currentPrice = currentPrice;
        this.priceCurrency = priceCurrency;
        this.walletCurrency = walletCurrency;
        this.walletValue = walletValue;
        this.walletCost = walletCost;
        this.walletUnrealised = walletUnrealised;
        this.walletFxImpact = walletFxImpact;
        this.openedAt = openedAt;
        this.syncedAt = syncedAt;
    }

    public BrokerAccount getAccount() {
        return account;
    }

    public String getBrokerTicker() {
        return brokerTicker;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getAveragePrice() {
        return averagePrice;
    }

    public BigDecimal getCurrentPrice() {
        return currentPrice;
    }

    public String getPriceCurrency() {
        return priceCurrency;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }
}
