package app.folio.email;

import java.math.BigDecimal;
import java.math.MathContext;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.email.PeriodSummary.Activity;
import app.folio.email.PeriodSummary.Dividends;
import app.folio.email.PeriodSummary.Payment;
import app.folio.email.PeriodSummary.Trade;
import app.folio.email.PeriodSummary.Upcoming;
import app.folio.history.PortfolioSnapshotService;

/**
 * Reads Trading 212's history for the round-ups: dividends, deposits and withdrawals, and orders, over a range
 * of London dates (inclusive). Unlike the snapshots these go back as far as the account does, so the year
 * review can compare whole years from the start.
 */
@Service
class BrokerActivityService {

    /** How many orders a round-up lists; the totals still cover the rest. */
    static final int TRADES_LISTED = 10;

    private final JdbcTemplate jdbc;
    private final SnapshotComparisons compare;

    BrokerActivityService(JdbcTemplate jdbc, SnapshotComparisons compare) {
        this.jdbc = jdbc;
        this.compare = compare;
    }

    /** Dividends paid between the two dates, oldest first. */
    Dividends dividends(LocalDate from, LocalDate to) {
        List<Payment> payments = jdbc.query("""
                select paid_on, coalesce(name, broker_ticker) as name, symbol, amount, currency
                from broker_dividend
                where paid_on >= ? and paid_on < ?
                order by paid_on, id
                """, (rs, i) -> new Payment(london(rs.getTimestamp("paid_on")), rs.getString("name"),
                        rs.getString("symbol"), compare.gbp(rs.getBigDecimal("amount"), rs.getString("currency"))),
                start(from), end(to));
        return new Dividends(sum(payments.stream().map(Payment::amount).toList()), payments);
    }

    /** Deposits, withdrawals and orders between the two dates. */
    Activity activity(LocalDate from, LocalDate to) {
        BigDecimal paidIn = BigDecimal.ZERO;
        BigDecimal withdrawn = BigDecimal.ZERO;
        for (var row : jdbc.queryForList("""
                select type, amount, currency from broker_transaction
                where occurred_at >= ? and occurred_at < ?""", start(from), end(to))) {
            String type = String.valueOf(row.get("type")).toUpperCase(Locale.ROOT);
            BigDecimal amount = compare.gbp(((BigDecimal) row.get("amount")).abs(), (String) row.get("currency"));
            if (amount == null) {
                continue;
            }
            if (type.startsWith("DEPOSIT")) {
                paidIn = paidIn.add(amount);
            } else if (type.startsWith("WITHDRAW")) {
                withdrawn = withdrawn.add(amount);
            }
        }

        List<Trade> trades = jdbc.query("""
                select filled_at, side, coalesce(name, broker_ticker) as name, symbol, net_value, realised_pl,
                       wallet_currency
                from broker_order
                where filled_at >= ? and filled_at < ?
                order by filled_at, id
                """, (rs, i) -> {
                    String currency = rs.getString("wallet_currency");
                    BigDecimal value = rs.getBigDecimal("net_value");
                    String side = rs.getString("side");
                    BigDecimal pl = "SELL".equals(side) ? compare.gbp(rs.getBigDecimal("realised_pl"), currency) : null;
                    return new Trade(london(rs.getTimestamp("filled_at")), side, rs.getString("name"),
                            rs.getString("symbol"), value == null ? null : compare.gbp(value.abs(), currency), pl);
                }, start(from), end(to));
        BigDecimal bought = sum(trades.stream().filter(t -> "BUY".equals(t.side())).map(Trade::value).toList());
        BigDecimal sold = sum(trades.stream().filter(t -> "SELL".equals(t.side())).map(Trade::value).toList());
        BigDecimal realised = sum(trades.stream().map(Trade::realisedPl).toList());
        return new Activity(paidIn, withdrawn, trades.size(), bought, sold, realised,
                trades.stream().limit(TRADES_LISTED).toList());
    }

    /**
     * Dividends expected between the two dates, estimated from the same dates a year earlier: each payment then
     * from a holding still held is expected again a year later, scaled from the shares held then to the shares
     * held at the latest snapshot. Holdings with no payment a year ago are left out, as are ones sold since.
     */
    Upcoming expected(LocalDate from, LocalDate to) {
        record Row(LocalDate paidOn, String name, String symbol, BigDecimal amount, String currency,
                   BigDecimal quantityThen, BigDecimal quantityNow) {
        }
        List<Row> rows = jdbc.query("""
                select d.paid_on, coalesce(d.name, d.broker_ticker) as name, d.symbol, d.amount, d.currency,
                       d.quantity, p.quantity as held
                from broker_dividend d
                join position_snapshot p
                  on p.as_of = (select max(as_of) from position_snapshot)
                 and p.account = d.account and p.broker_ticker = d.broker_ticker
                where d.paid_on >= ? and d.paid_on < ?
                order by d.paid_on, d.id
                """, (rs, i) -> new Row(london(rs.getTimestamp("paid_on")), rs.getString("name"),
                        rs.getString("symbol"), rs.getBigDecimal("amount"), rs.getString("currency"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("held")),
                start(from.minusYears(1)), end(to.minusYears(1)));
        List<Payment> payments = new ArrayList<>();
        for (Row r : rows) {
            BigDecimal amount = r.amount();
            if (r.quantityThen() != null && r.quantityThen().signum() > 0 && r.quantityNow() != null) {
                amount = amount.multiply(r.quantityNow()).divide(r.quantityThen(), MathContext.DECIMAL64);
            }
            BigDecimal pounds = SnapshotComparisons.money(compare.gbp(amount, r.currency()));
            if (pounds != null && pounds.signum() > 0) {
                payments.add(new Payment(r.paidOn().plusYears(1), r.name(), r.symbol(), pounds));
            }
        }
        payments.sort(Comparator.comparing(Payment::paidOn));
        return new Upcoming(from, to, sum(payments.stream().map(Payment::amount).toList()), payments);
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().filter(a -> a != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Timestamp start(LocalDate day) {
        return Timestamp.from(day.atStartOfDay(PortfolioSnapshotService.LONDON).toInstant());
    }

    private static Timestamp end(LocalDate day) {
        return start(day.plusDays(1));
    }

    private static LocalDate london(Timestamp t) {
        return t.toInstant().atZone(PortfolioSnapshotService.LONDON).toLocalDate();
    }
}
