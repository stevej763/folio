package app.folio.history;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.market.FxService;
import app.folio.trading212.BrokerTransaction;
import app.folio.trading212.BrokerTransactionRepository;

/**
 * Reads portfolio history: the daily snapshots summed across accounts in GBP, and the money paid in
 * (deposits less withdrawals) from Trading 212's cash movements.
 */
@Service
public class PortfolioHistoryService {

    private static final String GBP = "GBP";

    private final JdbcTemplate jdbc;
    private final BrokerTransactionRepository transactions;
    private final FxService fx;

    public PortfolioHistoryService(JdbcTemplate jdbc, BrokerTransactionRepository transactions, FxService fx) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.fx = fx;
    }

    /**
     * One day of history, in GBP. {@code netContributed} is deposits less withdrawals up to the end of that
     * day; null when no cash movements have been synced yet.
     */
    public record Point(LocalDate date, BigDecimal value, BigDecimal cash, BigDecimal investedValue,
                        BigDecimal investedCost, BigDecimal netContributed) {
    }

    public record Movement(LocalDate date, String type, BigDecimal amount, BigDecimal netContributed) {
    }

    /**
     * Money paid in, in GBP. {@code averageMonthly} is the net paid in per month over the last 12 months
     * (or since the first deposit, if that's more recent); null with no deposits.
     */
    public record Contributions(BigDecimal netContributed, BigDecimal averageMonthly, LocalDate firstDeposit,
                                List<Movement> movements) {
    }

    public List<Point> history(LocalDate from, LocalDate to) {
        record Row(LocalDate date, String currency, BigDecimal value, BigDecimal cash, BigDecimal investedValue,
                   BigDecimal investedCost) {
        }
        List<Row> rows = jdbc.query("""
                select as_of, currency, total_value, cash, invested_value, invested_cost
                from portfolio_snapshot
                where (cast(? as date) is null or as_of >= ?) and (cast(? as date) is null or as_of <= ?)
                order by as_of
                """, (rs, i) -> new Row(rs.getObject("as_of", LocalDate.class), rs.getString("currency"),
                        rs.getBigDecimal("total_value"), rs.getBigDecimal("cash"),
                        rs.getBigDecimal("invested_value"), rs.getBigDecimal("invested_cost")),
                date(from), date(from), date(to), date(to));

        TreeMap<LocalDate, BigDecimal> contributed = runningContributions();
        Map<LocalDate, Point> byDay = new LinkedHashMap<>();
        for (Row r : rows) {
            Point prev = byDay.get(r.date());
            BigDecimal netContributed = contributed.isEmpty() ? null
                    : contributed.floorEntry(r.date()) == null ? BigDecimal.ZERO
                    : contributed.floorEntry(r.date()).getValue();
            Point p = new Point(r.date(), gbp(r.value(), r.currency()), gbp(r.cash(), r.currency()),
                    gbp(r.investedValue(), r.currency()), gbp(r.investedCost(), r.currency()), netContributed);
            byDay.put(r.date(), prev == null ? p : new Point(r.date(), add(prev.value(), p.value()),
                    add(prev.cash(), p.cash()), add(prev.investedValue(), p.investedValue()),
                    add(prev.investedCost(), p.investedCost()), netContributed));
        }
        return List.copyOf(byDay.values());
    }

    public Contributions contributions(LocalDate today) {
        List<Movement> movements = new ArrayList<>();
        BigDecimal running = BigDecimal.ZERO;
        LocalDate firstDeposit = null;
        BigDecimal lastYear = BigDecimal.ZERO;
        LocalDate yearAgo = today.minusMonths(12);
        for (BrokerTransaction t : transactions.findAllByOrderByOccurredAtAsc()) {
            BigDecimal amount = gbp(t.contribution(), t.getCurrency());
            if (amount == null || amount.signum() == 0) {
                continue;
            }
            LocalDate day = t.getOccurredAt().atZone(PortfolioSnapshotService.LONDON).toLocalDate();
            if (firstDeposit == null && amount.signum() > 0) {
                firstDeposit = day;
            }
            running = running.add(amount);
            if (day.isAfter(yearAgo)) {
                lastYear = lastYear.add(amount);
            }
            movements.add(new Movement(day, t.getType(), amount, running));
        }
        BigDecimal average = null;
        if (firstDeposit != null) {
            LocalDate start = firstDeposit.isAfter(yearAgo) ? firstDeposit : yearAgo;
            long months = Math.max(1, Math.min(12,
                    java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(today)) + 1));
            average = lastYear.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
        }
        return new Contributions(running, average, firstDeposit, movements);
    }

    /** Net paid in by the end of each day that had a deposit or withdrawal. */
    private TreeMap<LocalDate, BigDecimal> runningContributions() {
        TreeMap<LocalDate, BigDecimal> out = new TreeMap<>();
        BigDecimal running = BigDecimal.ZERO;
        for (BrokerTransaction t : transactions.findAllByOrderByOccurredAtAsc()) {
            BigDecimal amount = gbp(t.contribution(), t.getCurrency());
            running = amount == null ? running : running.add(amount);
            out.put(t.getOccurredAt().atZone(PortfolioSnapshotService.LONDON).toLocalDate(), running);
        }
        return out;
    }

    private BigDecimal gbp(BigDecimal amount, String currency) {
        if (amount == null || currency == null || GBP.equalsIgnoreCase(currency)) {
            return amount;
        }
        return fx.toGbp(amount, currency).orElse(null);
    }

    private static BigDecimal add(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? null : a.add(b);
    }

    private static Date date(LocalDate d) {
        return d == null ? null : Date.valueOf(d);
    }
}
