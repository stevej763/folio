package app.newstracker.trading212;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** How a Trading 212 ticker maps to a company; {@code companyId} is null when no supported listing was found. */
@Entity
@Table(name = "broker_instrument")
public class BrokerInstrument {

    @Id
    private String brokerTicker;

    private String isin;
    private String name;
    private String currency;
    private Long companyId;

    @Column(nullable = false)
    private Instant checkedAt;

    protected BrokerInstrument() {
    }

    public BrokerInstrument(String brokerTicker) {
        this.brokerTicker = brokerTicker;
    }

    public void record(String isin, String name, String currency, Long companyId, Instant at) {
        this.isin = isin;
        this.name = name;
        this.currency = currency;
        this.companyId = companyId;
        this.checkedAt = at;
    }

    public String getBrokerTicker() {
        return brokerTicker;
    }

    public String getIsin() {
        return isin;
    }

    public String getName() {
        return name;
    }

    public String getCurrency() {
        return currency;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }
}
