package app.folio.email;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.calendar.TradingCalendar;
import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;
import app.folio.history.PortfolioHistoryService;
import app.folio.history.PortfolioHistoryService.Point;
import app.folio.market.Currencies;
import app.folio.market.FxService;

/**
 * Builds the daily email from the nightly snapshots, not live quotes, so it matches the Performance chart.
 * It compares the latest trading-day snapshot with the trading-day one before it: on a Monday that is Friday's
 * close against Thursday's, as weekend and bank holiday snapshots only repeat the last close.
 */
@Service
public class DailySummaryService {

    static final int MOVERS = 3;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final JdbcTemplate jdbc;
    private final PortfolioHistoryService history;
    private final FxService fx;
    private final TradingCalendar calendar;

    public DailySummaryService(JdbcTemplate jdbc, PortfolioHistoryService history, FxService fx,
                               TradingCalendar calendar) {
        this.jdbc = jdbc;
        this.history = history;
        this.fx = fx;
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
            dayChangePercent = percent(dayChange, start.value());
        }
        BigDecimal netContributed = end == null ? null : end.netContributed();
        BigDecimal totalGain = value == null || netContributed == null ? null : value.subtract(netContributed);

        List<Mover> movers = baseline == null ? List.of() : movers(baseline, asOf);
        List<Mover> gainers = movers.stream().filter(m -> m.changePercent().signum() > 0)
                .sorted(Comparator.comparing(Mover::changePercent).reversed()).limit(MOVERS).toList();
        List<Mover> losers = movers.stream().filter(m -> m.changePercent().signum() < 0)
                .sorted(Comparator.comparing(Mover::changePercent)).limit(MOVERS).toList();

        return Optional.of(new DailySummary(asOf, baseline, stale, value, end == null ? null : end.cash(),
                dayChange, dayChangePercent, netContributed, totalGain, percent(totalGain, netContributed),
                gainers, losers, baseline == null ? List.of() : indices(baseline, asOf)));
    }

    /**
     * Each index's move between the two closes, from the index snapshots. An index that didn't trade on
     * {@code asOf} (its quote is from an earlier day, e.g. a US holiday) is left out. Without a baseline
     * snapshot (the first night after the indices started being saved) its own day change is used.
     */
    private List<IndexMove> indices(LocalDate baseline, LocalDate asOf) {
        return jdbc.query("""
                select d.label, d.close, d.change_percent, b.close as before_close
                from index_snapshot d
                left join index_snapshot b on b.as_of = ? and b.symbol = d.symbol
                where d.as_of = ? and d.market_date = d.as_of
                order by d.label
                """, (rs, i) -> {
                    BigDecimal before = rs.getBigDecimal("before_close");
                    BigDecimal change = before != null && before.signum() > 0
                            ? rs.getBigDecimal("close").divide(before, MathContext.DECIMAL64).subtract(BigDecimal.ONE)
                                    .multiply(HUNDRED)
                            : rs.getBigDecimal("change_percent");
                    return change == null ? null
                            : new IndexMove(rs.getString("label"), change.setScale(2, RoundingMode.HALF_UP));
                }, Date.valueOf(baseline), Date.valueOf(asOf)).stream().filter(java.util.Objects::nonNull).toList();
    }

    /**
     * Each position held at both closes, with its price change. A ticker held in more than one account is one
     * mover, with the impacts added together. Impact is worked out from the position's value in the account's
     * currency (so pence-priced shares need no special handling): value × change / (1 + change).
     */
    private List<Mover> movers(LocalDate baseline, LocalDate asOf) {
        record Row(String ticker, String name, String symbol, BigDecimal priceNow, BigDecimal priceBefore,
                   BigDecimal walletValue, String walletCurrency) {
        }
        List<Row> rows = jdbc.query("""
                select d.broker_ticker, c.name, c.symbol, d.current_price, b.current_price as before_price,
                       d.wallet_value, d.wallet_currency
                from position_snapshot d
                join position_snapshot b
                  on b.as_of = ? and b.account = d.account and b.broker_ticker = d.broker_ticker
                left join company c on c.id = d.company_id
                where d.as_of = ? and d.current_price is not null and b.current_price > 0
                """, (rs, i) -> new Row(rs.getString("broker_ticker"), rs.getString("name"), rs.getString("symbol"),
                        rs.getBigDecimal("current_price"), rs.getBigDecimal("before_price"),
                        rs.getBigDecimal("wallet_value"), rs.getString("wallet_currency")),
                Date.valueOf(baseline), Date.valueOf(asOf));

        Map<String, Mover> byTicker = new LinkedHashMap<>();
        for (Row r : rows) {
            BigDecimal change = r.priceNow().divide(r.priceBefore(), MathContext.DECIMAL64).subtract(BigDecimal.ONE);
            BigDecimal impact = null;
            if (r.walletValue() != null) {
                BigDecimal local = r.walletValue().multiply(change)
                        .divide(BigDecimal.ONE.add(change), MathContext.DECIMAL64);
                impact = r.walletCurrency() == null || Currencies.GBP.equalsIgnoreCase(r.walletCurrency()) ? local
                        : fx.toGbp(local, r.walletCurrency()).orElse(null);
            }
            Mover mover = new Mover(r.name() == null ? r.ticker() : r.name(), r.symbol(),
                    change.multiply(HUNDRED).setScale(2, RoundingMode.HALF_UP), money(impact));
            byTicker.merge(r.ticker(), mover, (a, b) -> new Mover(a.name(), a.symbol(), a.changePercent(),
                    a.impact() == null || b.impact() == null ? null : a.impact().add(b.impact())));
        }
        return List.copyOf(byTicker.values());
    }

    private static Point find(List<Point> points, LocalDate day) {
        return points.stream().filter(p -> p.date().equals(day)).findFirst().orElse(null);
    }

    private static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        if (part == null || whole == null || whole.signum() <= 0) {
            return null;
        }
        return part.multiply(HUNDRED).divide(whole, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP);
    }
}
