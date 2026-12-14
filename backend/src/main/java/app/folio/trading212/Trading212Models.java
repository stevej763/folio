package app.folio.trading212;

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

    /** One page of a history list; follow {@code nextPagePath} until it is null. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page<T>(java.util.List<T> items, String nextPagePath) {
    }

    /** A historical order and, when it executed, its fill. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HistoricalOrder(Order order, Fill fill) {
    }

    /** {@code side} is BUY or SELL; older responses mark sells with a negative quantity instead. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Order(Long id, String ticker, Instrument instrument, String type, String side, String status,
                        BigDecimal quantity, BigDecimal filledQuantity, BigDecimal filledValue, String currency,
                        Instant createdAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fill(Long id, Instant filledAt, BigDecimal price, BigDecimal quantity, String type,
                       FillWalletImpact walletImpact) {
    }

    /**
     * Amounts in the account currency. {@code taxes} is kept loose (a list of charges, each with a
     * {@code quantity}) because its shape isn't pinned down in the docs.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FillWalletImpact(String currency, BigDecimal fxRate, BigDecimal netValue,
                                   BigDecimal realisedProfitLoss, Object taxes) {
    }

    /** A dividend paid out. {@code amount} is in the account currency; {@code grossAmountPerShare} in the instrument's. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dividend(String ticker, String tickerCurrency, Instrument instrument, BigDecimal amount,
                           String currency, BigDecimal grossAmountPerShare, BigDecimal quantity, Instant paidOn,
                           String reference, String type) {
    }

    /**
     * A cash movement: {@code type} is DEPOSIT, WITHDRAW, FEE or TRANSFER. {@code amount} is in the account
     * currency; {@code currency} is not always sent.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Transaction(String type, BigDecimal amount, String currency, String reference, Instant dateTime) {
    }
}
