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
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;
import app.folio.market.Currencies;
import app.folio.market.FxService;

/**
 * Compares two snapshot closes: each holding's price move and each market index's move between them. Shared
 * by the daily email and the round-ups, which differ only in how far apart the two closes are.
 */
@Component
class SnapshotComparisons {

    static final int MOVERS = 3;
    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final JdbcTemplate jdbc;
    private final FxService fx;

    SnapshotComparisons(JdbcTemplate jdbc, FxService fx) {
        this.jdbc = jdbc;
        this.fx = fx;
    }

    /**
     * Each index's move between the two closes, from the index snapshots. An index that didn't trade on
     * {@code asOf} (its quote is from an earlier day, e.g. a US holiday) is left out. Without a
     * {@code baseline} row it falls back to the index's own day change when {@code ownChangeFallback} is set
     * (right for the daily email, wrong over a longer period), and is otherwise left out.
     */
    List<IndexMove> indices(LocalDate baseline, LocalDate asOf, boolean ownChangeFallback) {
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
                            : ownChangeFallback ? rs.getBigDecimal("change_percent") : null;
                    return change == null ? null
                            : new IndexMove(rs.getString("label"), change.setScale(2, RoundingMode.HALF_UP));
                }, Date.valueOf(baseline), Date.valueOf(asOf)).stream().filter(Objects::nonNull).toList();
    }

    /**
     * Each position held at both closes, with its price change. A ticker held in more than one account is one
     * mover, with the impacts added together. Impact is worked out from the position's value in the account's
     * currency (so pence-priced shares need no special handling): value × change / (1 + change).
     */
    List<Mover> movers(LocalDate baseline, LocalDate asOf) {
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
                impact = gbp(local, r.walletCurrency());
            }
            Mover mover = new Mover(r.name() == null ? r.ticker() : r.name(), r.symbol(),
                    change.multiply(HUNDRED).setScale(2, RoundingMode.HALF_UP), money(impact));
            byTicker.merge(r.ticker(), mover, (a, b) -> new Mover(a.name(), a.symbol(), a.changePercent(),
                    a.impact() == null || b.impact() == null ? null : a.impact().add(b.impact())));
        }
        return List.copyOf(byTicker.values());
    }

    /** The biggest risers, best first. */
    static List<Mover> gainers(List<Mover> movers) {
        return movers.stream().filter(m -> m.changePercent().signum() > 0)
                .sorted(Comparator.comparing(Mover::changePercent).reversed()).limit(MOVERS).toList();
    }

    /** The biggest fallers, worst first. */
    static List<Mover> losers(List<Mover> movers) {
        return movers.stream().filter(m -> m.changePercent().signum() < 0)
                .sorted(Comparator.comparing(Mover::changePercent)).limit(MOVERS).toList();
    }

    /** {@code amount} in pounds; null when the currency can't be converted. */
    BigDecimal gbp(BigDecimal amount, String currency) {
        if (amount == null) {
            return null;
        }
        return currency == null || Currencies.GBP.equalsIgnoreCase(currency) ? amount
                : fx.toGbp(amount, currency).orElse(null);
    }

    static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        if (part == null || whole == null || whole.signum() <= 0) {
            return null;
        }
        return part.multiply(HUNDRED).divide(whole, 2, RoundingMode.HALF_UP);
    }

    static BigDecimal money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP);
    }
}
