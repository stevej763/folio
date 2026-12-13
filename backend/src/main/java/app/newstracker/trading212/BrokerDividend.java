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

/** A dividend paid into a Trading 212 account. */
@Entity
@Table(name = "broker_dividend")
public class BrokerDividend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BrokerAccount account;

    @Column(nullable = false)
    private String reference;

    @Column(nullable = false)
    private String brokerTicker;

    private String symbol;
    private String name;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(nullable = false)
    private String currency;

    private BigDecimal grossPerShare;
    private String tickerCurrency;
    private BigDecimal quantity;

    @Column(nullable = false)
    private Instant paidOn;

    private String dividendType;

    protected BrokerDividend() {
    }

    public BrokerDividend(BrokerAccount account, String reference, String brokerTicker, String symbol, String name,
                          BigDecimal amount, String currency, BigDecimal grossPerShare, String tickerCurrency,
                          BigDecimal quantity, Instant paidOn, String dividendType) {
        this.account = account;
        this.reference = reference;
        this.brokerTicker = brokerTicker;
        this.symbol = symbol;
        this.name = name;
        this.amount = amount;
        this.currency = currency;
        this.grossPerShare = grossPerShare;
        this.tickerCurrency = tickerCurrency;
        this.quantity = quantity;
        this.paidOn = paidOn;
        this.dividendType = dividendType;
    }

    public BrokerAccount getAccount() {
        return account;
    }

    public String getReference() {
        return reference;
    }

    public String getBrokerTicker() {
        return brokerTicker;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getGrossPerShare() {
        return grossPerShare;
    }

    public String getTickerCurrency() {
        return tickerCurrency;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public Instant getPaidOn() {
        return paidOn;
    }

    public String getDividendType() {
        return dividendType;
    }
}
