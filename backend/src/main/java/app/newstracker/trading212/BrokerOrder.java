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

/** A filled Trading 212 order: a buy or a sell. */
@Entity
@Table(name = "broker_order")
public class BrokerOrder {

    public enum Side {
        BUY, SELL
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BrokerAccount account;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private String brokerTicker;

    private String symbol;
    private String name;
    private String isin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Side side;

    private String orderType;

    @Column(nullable = false)
    private BigDecimal quantity;

    private BigDecimal price;
    private String priceCurrency;

    @Column(nullable = false)
    private Instant filledAt;

    private String walletCurrency;
    private BigDecimal netValue;
    private BigDecimal realisedPl;
    private BigDecimal fees;
    private BigDecimal fxRate;

    protected BrokerOrder() {
    }

    public BrokerOrder(BrokerAccount account, Long orderId, String brokerTicker, String symbol, String name,
                       String isin, Side side, String orderType, BigDecimal quantity, BigDecimal price,
                       String priceCurrency, Instant filledAt, String walletCurrency, BigDecimal netValue,
                       BigDecimal realisedPl, BigDecimal fees, BigDecimal fxRate) {
        this.account = account;
        this.orderId = orderId;
        this.brokerTicker = brokerTicker;
        this.symbol = symbol;
        this.name = name;
        this.isin = isin;
        this.side = side;
        this.orderType = orderType;
        this.quantity = quantity;
        this.price = price;
        this.priceCurrency = priceCurrency;
        this.filledAt = filledAt;
        this.walletCurrency = walletCurrency;
        this.netValue = netValue;
        this.realisedPl = realisedPl;
        this.fees = fees;
        this.fxRate = fxRate;
    }

    public BrokerAccount getAccount() {
        return account;
    }

    public Long getOrderId() {
        return orderId;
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

    public Side getSide() {
        return side;
    }

    public String getOrderType() {
        return orderType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getPriceCurrency() {
        return priceCurrency;
    }

    public Instant getFilledAt() {
        return filledAt;
    }

    public String getWalletCurrency() {
        return walletCurrency;
    }

    public BigDecimal getNetValue() {
        return netValue;
    }

    public BigDecimal getRealisedPl() {
        return realisedPl;
    }

    public BigDecimal getFees() {
        return fees;
    }
}
