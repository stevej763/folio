package app.folio.trading212;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import app.folio.trading212.HoldingsWriter.Fetched;
import app.folio.trading212.HoldingsWriter.MappedPosition;
import app.folio.trading212.Trading212Models.AccountSummary;
import app.folio.trading212.Trading212Models.Position;

/**
 * Syncs owned holdings from Trading 212, which is their source of truth. Runs one at a time; a request
 * made while a sync is running is skipped.
 */
@Service
public class Trading212SyncService {

    private static final Logger log = LoggerFactory.getLogger(Trading212SyncService.class);

    private final Trading212Client client;
    private final InstrumentResolver resolver;
    private final HoldingsWriter writer;
    private final Trading212Metrics metrics;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();

    public Trading212SyncService(Trading212Client client, InstrumentResolver resolver, HoldingsWriter writer,
                                 Trading212Metrics metrics) {
        this.client = client;
        this.resolver = resolver;
        this.writer = writer;
        this.metrics = metrics;
        this.clock = Clock.systemUTC();
    }

    public enum Result {
        SYNCED, PARTIAL, FAILED, BUSY, NOT_CONFIGURED
    }

    public record SyncResult(Result result, int holdings, int added, int sold, List<String> errors) {
    }

    public boolean isConfigured() {
        return client.isConfigured();
    }

    public boolean isRunning() {
        return lock.isLocked();
    }

    /** @param force also retries instruments that couldn't be matched to a company recently */
    public SyncResult sync(boolean force) {
        if (!client.isConfigured()) {
            return new SyncResult(Result.NOT_CONFIGURED, 0, 0, 0, List.of());
        }
        if (!lock.tryLock()) {
            return new SyncResult(Result.BUSY, 0, 0, 0, List.of());
        }
        try {
            return run(force);
        } finally {
            lock.unlock();
        }
    }

    private SyncResult run(boolean force) {
        Instant now = clock.instant();
        Map<BrokerAccount, Fetched> fetched = new EnumMap<>(BrokerAccount.class);
        List<String> errors = new ArrayList<>();
        for (BrokerAccount account : client.accounts()) {
            try {
                List<Position> positions = client.positions(account);
                AccountSummary summary = client.accountSummary(account);
                if (positions.isEmpty()) {
                    checkReallyEmpty(summary);
                }
                List<MappedPosition> mapped = new ArrayList<>();
                for (Position p : positions) {
                    Long companyId = p.instrument() == null || p.instrument().ticker() == null ? null
                            : resolver.resolve(p.instrument(), force, now).orElse(null);
                    if (p.instrument() != null && p.instrument().ticker() != null) {
                        mapped.add(new MappedPosition(p, companyId));
                    }
                }
                fetched.put(account, new Fetched(mapped, summary));
            } catch (RuntimeException e) {
                String error = describe(e);
                log.warn("Trading 212 {} sync failed: {}", account, error);
                errors.add(account + ": " + error);
                writer.recordFailure(account, error, now);
            }
        }
        if (fetched.isEmpty()) {
            metrics.sync("holdings", Trading212Metrics.Outcome.FAILED);
            return new SyncResult(Result.FAILED, 0, 0, 0, errors);
        }
        boolean complete = errors.isEmpty();
        var outcome = writer.apply(fetched, EnumSet.copyOf(client.accounts()), complete, now);
        log.info("Trading 212 sync: {} holdings, {} new, {} sold{}", outcome.holdings(), outcome.added(),
                outcome.sold(), complete ? "" : " (incomplete: sold check skipped)");
        metrics.sync("holdings", complete ? Trading212Metrics.Outcome.SUCCESS : Trading212Metrics.Outcome.PARTIAL);
        return new SyncResult(complete ? Result.SYNCED : Result.PARTIAL, outcome.holdings(), outcome.added(),
                outcome.sold(), errors);
    }

    /**
     * An empty position list would mark every holding as sold, so it is only trusted when the account
     * summary agrees that nothing is invested.
     */
    private static void checkReallyEmpty(AccountSummary summary) {
        BigDecimal invested = summary == null || summary.investments() == null ? null
                : summary.investments().currentValue();
        if (invested == null || invested.signum() != 0) {
            throw new IllegalStateException("no positions returned, but the account summary shows "
                    + (invested == null ? "no figures" : invested + " invested") + "; not treating this as sold");
        }
    }

    static String describe(RuntimeException e) {
        if (e instanceof RestClientResponseException http) {
            return switch (http.getStatusCode().value()) {
                case 401 -> "API key or secret rejected (401)";
                case 403 -> "API key lacks a permission (403): " + http.getResponseBodyAsString();
                case 429 -> "rate limited by Trading 212 (429)";
                default -> "HTTP " + http.getStatusCode().value() + " " + http.getStatusText();
            };
        }
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
