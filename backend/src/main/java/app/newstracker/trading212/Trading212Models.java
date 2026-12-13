package app.newstracker.trading212;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Response shapes from the Trading 212 public API (v0). Unknown fields are ignored. */
public final class Trading212Models {

    private Trading212Models() {
    }

    /** {@code ticker} is T212's own, e.g. {@code VODl_EQ} or {@code AAPL_US_EQ}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Instrument(String ticker, String name, String isin, String currency) {
    }

    /** Amounts in the account's primary currency. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WalletImpact(String currency, BigDecimal currentValue, BigDecimal totalCost,
                               BigDecimal unrealizedProfitLoss, BigDecimal fxImpact) {
    }

    /** One open position. Prices are per share, in the instrument's currency. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Position(Instrument instrument, BigDecimal quantity, BigDecimal quantityInPies,
                           BigDecimal averagePricePaid, BigDecimal currentPrice, Instant createdAt,
                           WalletImpact walletImpact) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cash(BigDecimal availableToTrade, BigDecimal inPies, BigDecimal reservedForOrders) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Investments(BigDecimal currentValue, BigDecimal totalCost, BigDecimal realizedProfitLoss,
                              BigDecimal unrealizedProfitLoss) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AccountSummary(Long id, String currency, BigDecimal totalValue, Cash cash, Investments investments) {
    }
}
