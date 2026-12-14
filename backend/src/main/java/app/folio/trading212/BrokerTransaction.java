package app.folio.trading212;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A cash movement in a Trading 212 account: a deposit, withdrawal, fee or transfer. */
@Entity
@Table(name = "broker_transaction")
public class BrokerTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BrokerAccount account;

    @Column(nullable = false)
    private String reference;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(nullable = false)
    private String currency;

    @Column(nullable = false)
    private Instant occurredAt;

    protected BrokerTransaction() {
    }

    public BrokerTransaction(BrokerAccount account, String reference, String type, BigDecimal amount, String currency,
                             Instant occurredAt) {
        this.account = account;
        this.reference = reference;
        this.type = type;
        this.amount = amount;
        this.currency = currency;
        this.occurredAt = occurredAt;
    }

    /**
     * What this movement adds to the money paid in: positive for a deposit, negative for a withdrawal, zero
     * for anything else. The sign is set here because T212 may report a withdrawal as a positive amount.
     */
    public BigDecimal contribution() {
        String t = type.toUpperCase(Locale.ROOT);
        if (t.startsWith("DEPOSIT")) {
            return amount.abs();
        }
        if (t.startsWith("WITHDRAW")) {
            return amount.abs().negate();
        }
        return BigDecimal.ZERO;
    }

    public BrokerAccount getAccount() {
        return account;
    }

    public String getReference() {
        return reference;
    }

    public String getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
