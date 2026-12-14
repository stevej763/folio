package app.folio.email;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What the daily email reports: the portfolio at the close of {@code asOf}, compared with the close of the
 * trading day before ({@code baseline}). Amounts are GBP; any of them may be null when a figure is unknown.
 *
 * @param baseline      the previous weekday snapshot; null when {@code asOf} is the first one
 * @param stale         true when {@code asOf} isn't the last weekday before today (a missed snapshot)
 * @param dayChange     the change in value, less any money paid in or taken out in between
 * @param totalGain     value less net contributed; null before deposits have been synced
 */
public record DailySummary(LocalDate asOf, LocalDate baseline, boolean stale, BigDecimal value, BigDecimal cash,
                           BigDecimal dayChange, BigDecimal dayChangePercent, BigDecimal netContributed,
                           BigDecimal totalGain, BigDecimal totalGainPercent, List<Mover> gainers,
                           List<Mover> losers) {

    /** A holding's price move between the two closes; {@code impact} is roughly what it did to the value. */
    public record Mover(String name, String symbol, BigDecimal changePercent, BigDecimal impact) {
    }
}
