package app.folio.history;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.config.AppProperties;
import app.folio.config.AppProperties.IndexDef;
import app.folio.market.Quote;
import app.folio.market.YahooQuoteProvider;

/**
 * Saves the closes of the market indices (the dashboard strip's, from app.market.indices) alongside the
 * nightly portfolio snapshot. Exchange rates in that list (GBPUSD=X) aren't indices and are left out.
 */
@Service
public class IndexSnapshotService {

    private static final Logger log = LoggerFactory.getLogger(IndexSnapshotService.class);

    private final YahooQuoteProvider yahoo;
    private final JdbcTemplate jdbc;
    private final List<IndexDef> indices;
    private final Clock clock = Clock.systemUTC();

    public IndexSnapshotService(YahooQuoteProvider yahoo, JdbcTemplate jdbc, AppProperties props) {
        this.yahoo = yahoo;
        this.jdbc = jdbc;
        this.indices = props.market() == null || props.market().indices() == null ? List.of()
                : props.market().indices().stream().filter(d -> isIndex(d.symbol())).toList();
    }

    static boolean isIndex(String symbol) {
        return symbol != null && !symbol.endsWith("=X");
    }

    /** Saves each index's latest close dated {@code asOf}, replacing any saved for that day. Returns those saved. */
    public List<String> snapshot(LocalDate asOf) {
        Instant now = clock.instant();
        List<String> saved = new ArrayList<>();
        for (IndexDef def : indices) {
            try {
                Optional<Quote> quote = yahoo.quoteRaw(def.symbol());
                if (quote.isEmpty() || quote.get().price() == null) {
                    log.warn("Index snapshot {}: no price for {}", asOf, def.symbol());
                    continue;
                }
                save(asOf, def, quote.get(), now);
                saved.add(def.symbol());
            } catch (RuntimeException e) {
                log.warn("Index snapshot {}: {} failed: {}", asOf, def.symbol(), e.getMessage());
            }
        }
        log.info("Index snapshot {}: saved {}", asOf, saved);
        return saved;
    }

    private void save(LocalDate asOf, IndexDef def, Quote q, Instant now) {
        LocalDate marketDate = q.asOf() == null ? null : LocalDate.ofInstant(q.asOf(), PortfolioSnapshotService.LONDON);
        jdbc.update("""
                insert into index_snapshot (as_of, symbol, label, close, previous_close, change_percent, currency,
                                            market_date, taken_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (as_of, symbol) do update set
                    label = excluded.label, close = excluded.close, previous_close = excluded.previous_close,
                    change_percent = excluded.change_percent, currency = excluded.currency,
                    market_date = excluded.market_date, taken_at = excluded.taken_at
                """, Date.valueOf(asOf), def.symbol(), def.label(), q.price(), q.previousClose(), q.changePercent(),
                q.currency(), marketDate == null ? null : Date.valueOf(marketDate), Timestamp.from(now));
    }

    public boolean has(LocalDate asOf) {
        Integer n = jdbc.queryForObject("select count(*) from index_snapshot where as_of = ?", Integer.class,
                Date.valueOf(asOf));
        return n != null && n > 0;
    }
}
