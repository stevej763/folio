package app.newstracker.trading212;

import java.math.BigDecimal;
import java.time.Instant;

import app.newstracker.trading212.Trading212Models.AccountSummary;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The latest Trading 212 account summary for one account, in the account's currency. */
@Entity
@Table(name = "broker_account_snapshot")
public class BrokerAccountSnapshot {

    @Id
    @Enumerated(EnumType.STRING)
    private BrokerAccount account;

    private Long brokerId;

    @Column(nullable = false)
    private String currency;

    private BigDecimal totalValue;
    private BigDecimal cashAvailable;
    private BigDecimal cashInPies;
    private BigDecimal cashReserved;
    private BigDecimal investedValue;
    private BigDecimal investedCost;
    private BigDecimal realisedPl;
    private BigDecimal unrealisedPl;

    @Column(nullable = false)
    private Instant syncedAt;

    protected BrokerAccountSnapshot() {
    }

    public BrokerAccountSnapshot(BrokerAccount account) {
        this.account = account;
    }

    public void update(AccountSummary s, Instant at) {
        this.brokerId = s.id();
        this.currency = s.currency();
        this.totalValue = s.totalValue();
        this.cashAvailable = s.cash() == null ? null : s.cash().availableToTrade();
        this.cashInPies = s.cash() == null ? null : s.cash().inPies();
        this.cashReserved = s.cash() == null ? null : s.cash().reservedForOrders();
        this.investedValue = s.investments() == null ? null : s.investments().currentValue();
        this.investedCost = s.investments() == null ? null : s.investments().totalCost();
        this.realisedPl = s.investments() == null ? null : s.investments().realizedProfitLoss();
        this.unrealisedPl = s.investments() == null ? null : s.investments().unrealizedProfitLoss();
        this.syncedAt = at;
    }

    public BrokerAccount getAccount() {
        return account;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getTotalValue() {
        return totalValue;
    }

    public BigDecimal getCashAvailable() {
        return cashAvailable;
    }

    public BigDecimal getCashInPies() {
        return cashInPies;
    }

    public BigDecimal getCashReserved() {
        return cashReserved;
    }

    public BigDecimal getInvestedValue() {
        return investedValue;
    }

    public BigDecimal getInvestedCost() {
        return investedCost;
    }

    public BigDecimal getRealisedPl() {
        return realisedPl;
    }

    public BigDecimal getUnrealisedPl() {
        return unrealisedPl;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }
}
