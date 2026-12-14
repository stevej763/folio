package app.folio.email;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.calendar.TradingCalendar;
import app.folio.email.DailySummary.Mover;
import app.folio.history.PortfolioHistoryService;
import app.folio.history.PortfolioHistoryService.Point;

/**
 * Builds the daily email from the nightly snapshots, not live quotes, so it matches the Performance chart.
 * It compares the latest trading-day snapshot with the trading-day one before it: on a Monday that is Friday's
 * close against Thursday's, as weekend and bank holiday snapshots only repeat the last close.
 */
@Service
public class DailySummaryService {

    private final JdbcTemplate jdbc;
    private final PortfolioHistoryService history;
    private final SnapshotComparisons compare;
    private final TradingCalendar calendar;

    public DailySummaryService(JdbcTemplate jdbc, PortfolioHistoryService history, SnapshotComparisons compare,
                               TradingCalendar calendar) {
        this.jdbc = jdbc;
        this.history = history;
        this.compare = compare;
        this.calendar = calendar;
    }

    /** The summary to send on {@code today} (a London date); empty when there are no snapshots before it. */
    public Optional<DailySummary> summary(LocalDate today) {
        List<LocalDate> recent = jdbc.queryForList(
                "select distinct as_of from portfolio_snapshot where as_of < ? order by as_of desc limit 14",
                LocalDate.class, Date.valueOf(today));
        if (recent.isEmpty()) {
            return Optional.empty();
        }
        var trading = calendar.tradingDays(recent.getLast(), today);
        List<LocalDate> days = recent.stream().filter(trading).toList();
        if (days.isEmpty()) {
            return Optional.empty();
        }
        LocalDate asOf = days.get(0);
        LocalDate baseline = days.size() > 1 ? days.get(1) : null;
        boolean stale = !asOf.equals(calendar.previousTradingDay(today));

        List<Point> points = history.history(baseline == null ? asOf : baseline, asOf);
        Point end = find(points, asOf);
        Point start = baseline == null ? null : find(points, baseline);

        BigDecimal value = end == null ? null : end.value();
        BigDecimal dayChange = null;
        BigDecimal dayChangePercent = null;
        if (start != null && value != null && start.value() != null) {
            BigDecimal paidIn = end.netContributed() == null || start.netContributed() == null ? BigDecimal.ZERO
                    : end.netContributed().subtract(start.netContributed());
            dayChange = value.subtract(start.value()).subtract(paidIn);
            dayChangePercent = SnapshotComparisons.percent(dayChange, start.value());
        }
        BigDecimal netContributed = end == null ? null : end.netContributed();
        BigDecimal totalGain = value == null || netContributed == null ? null : value.subtract(netContributed);

        List<Mover> movers = baseline == null ? List.of() : compare.movers(baseline, asOf);

        return Optional.of(new DailySummary(asOf, baseline, stale, value, end == null ? null : end.cash(),
                dayChange, dayChangePercent, netContributed, totalGain, SnapshotComparisons.percent(totalGain, netContributed),
                SnapshotComparisons.gainers(movers), SnapshotComparisons.losers(movers),
                baseline == null ? List.of() : compare.indices(baseline, asOf, true)));
    }

    private static Point find(List<Point> points, LocalDate day) {
        return points.stream().filter(p -> p.date().equals(day)).findFirst().orElse(null);
    }

}
