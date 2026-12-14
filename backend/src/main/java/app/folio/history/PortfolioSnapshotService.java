package app.folio.history;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import app.folio.trading212.BrokerAccount;
import app.folio.trading212.BrokerAccountSnapshot;
import app.folio.trading212.BrokerAccountSnapshotRepository;
import app.folio.trading212.Trading212Client;
import app.folio.trading212.Trading212SyncService;

/**
 * Saves the day's Trading 212 account figures and positions as one point of portfolio history. It syncs
 * first so the figures are fresh. An account whose figures weren't refreshed recently (sync failed, or
 * T212 is unreachable) is skipped rather than saved, so a stale value is never recorded as a real day.
 */
@Service
public class PortfolioSnapshotService {

    private static final Logger log = LoggerFactory.getLogger(PortfolioSnapshotService.class);
    public static final ZoneId LONDON = ZoneId.of("Europe/London");

    private final Trading212SyncService sync;
    private final Trading212Client client;
    private final BrokerAccountSnapshotRepository accounts;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Duration maxAge;
    private final Clock clock = Clock.systemUTC();
    private final ReentrantLock lock = new ReentrantLock();
    private volatile Outcome lastRun;

    public PortfolioSnapshotService(Trading212SyncService sync, Trading212Client client,
                                    BrokerAccountSnapshotRepository accounts, JdbcTemplate jdbc, TransactionTemplate tx,
                                    @Value("${app.history.max-age:PT3H}") Duration maxAge) {
        this.sync = sync;
        this.client = client;
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.tx = tx;
        this.maxAge = maxAge;
    }

    /** What a snapshot run saved and skipped. */
    public record Outcome(LocalDate asOf, Instant at, List<BrokerAccount> saved, List<String> skipped) {
    }

    public boolean isConfigured() {
        return sync.isConfigured();
    }

    /** Today's date in London. */
    public LocalDate today() {
        return LocalDate.now(clock.withZone(LONDON));
    }

    /** Saves a snapshot dated {@code asOf}, replacing any already saved for that day. */
    public Outcome snapshot(LocalDate asOf) {
        if (!sync.isConfigured()) {
            return new Outcome(asOf, clock.instant(), List.of(), List.of("Trading 212 is not set up"));
        }
        lock.lock();
        try {
            var result = sync.sync(false);
            if (result.result() == Trading212SyncService.Result.BUSY) {
                awaitRunningSync();   // a scheduled sync is under way: its figures are as fresh as ours would be
            }
            if (result.result() == Trading212SyncService.Result.FAILED) {
                log.warn("Snapshot {}: Trading 212 sync failed ({}); only figures fresher than {} are saved",
                        asOf, String.join("; ", result.errors()), maxAge);
            }
            Instant now = clock.instant();
            List<BrokerAccount> saved = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            for (BrokerAccount account : client.accounts()) {
                Optional<BrokerAccountSnapshot> figures = accounts.findById(account);
                if (figures.isEmpty()) {
                    skipped.add(account + ": never synced");
                } else if (figures.get().getSyncedAt().isBefore(now.minus(maxAge))) {
                    skipped.add(account + ": figures last synced " + figures.get().getSyncedAt());
                } else {
                    tx.executeWithoutResult(status -> save(asOf, figures.get(), now));
                    saved.add(account);
                }
            }
            skipped.forEach(s -> log.warn("Snapshot {} skipped {}", asOf, s));
            log.info("Snapshot {}: saved {}", asOf, saved);
            Outcome outcome = new Outcome(asOf, now, List.copyOf(saved), List.copyOf(skipped));
            lastRun = outcome;
            return outcome;
        } finally {
            lock.unlock();
        }
    }

    private void awaitRunningSync() {
        Instant giveUp = clock.instant().plus(Duration.ofMinutes(5));
        while (sync.isRunning() && clock.instant().isBefore(giveUp)) {
            try {
                Thread.sleep(1_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void save(LocalDate asOf, BrokerAccountSnapshot s, Instant now) {
        String account = s.getAccount().name();
        Date day = Date.valueOf(asOf);
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, invested_value,
                                                invested_cost, realised_pl, unrealised_pl, taken_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (as_of, account) do update set
                    currency = excluded.currency, total_value = excluded.total_value, cash = excluded.cash,
                    invested_value = excluded.invested_value, invested_cost = excluded.invested_cost,
                    realised_pl = excluded.realised_pl, unrealised_pl = excluded.unrealised_pl,
                    taken_at = excluded.taken_at
                """, day, account, s.getCurrency(), s.getTotalValue(), s.getCashAvailable(), s.getInvestedValue(),
                s.getInvestedCost(), s.getRealisedPl(), s.getUnrealisedPl(), Timestamp.from(now));
        jdbc.update("delete from position_snapshot where as_of = ? and account = ?", day, account);
        jdbc.update("""
                insert into position_snapshot (as_of, account, broker_ticker, company_id, quantity, current_price,
                                               price_currency, wallet_currency, wallet_value, wallet_cost)
                select ?, account, broker_ticker, company_id, quantity, current_price, price_currency,
                       wallet_currency, wallet_value, wallet_cost
                from broker_position where account = ?
                """, day, account);
    }

    public boolean has(LocalDate asOf) {
        Integer n = jdbc.queryForObject("select count(*) from portfolio_snapshot where as_of = ?", Integer.class,
                Date.valueOf(asOf));
        return n != null && n > 0;
    }

    /** The latest day with a snapshot, and the outcome of the last run since startup. */
    public record Status(LocalDate latest, long days, Outcome lastRun) {
    }

    public Status status() {
        LocalDate latest = jdbc.queryForObject("select max(as_of) from portfolio_snapshot", LocalDate.class);
        Long days = jdbc.queryForObject("select count(distinct as_of) from portfolio_snapshot", Long.class);
        return new Status(latest, days == null ? 0 : days, lastRun);
    }
}
