package app.newstracker.trading212;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import app.newstracker.ingest.ProviderCursor;
import app.newstracker.ingest.ProviderCursorRepository;

@RestController
@RequestMapping("/api/trading212")
public class Trading212Controller {

    private final Trading212SyncService sync;
    private final Trading212Client client;
    private final ProviderCursorRepository cursors;
    private final BrokerPositionRepository positions;
    private final BrokerInstrumentRepository instruments;
    private final TaskExecutor executor;
    private final BrokerAccountSnapshotRepository snapshots;

    public Trading212Controller(Trading212SyncService sync, Trading212Client client, ProviderCursorRepository cursors,
                                BrokerPositionRepository positions, BrokerInstrumentRepository instruments,
                                BrokerAccountSnapshotRepository snapshots,
                                @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.sync = sync;
        this.client = client;
        this.cursors = cursors;
        this.positions = positions;
        this.instruments = instruments;
        this.executor = executor;
        this.snapshots = snapshots;
    }

    /** Figures are T212's own, in {@code currency} (the account's primary currency); null before the first sync. */
    public record AccountFigures(String currency, BigDecimal totalValue, BigDecimal cashAvailable, BigDecimal cashInPies,
                                 BigDecimal cashReserved, BigDecimal investedValue, BigDecimal investedCost,
                                 BigDecimal realisedProfitLoss, BigDecimal unrealisedProfitLoss, Instant asOf) {

        static AccountFigures from(BrokerAccountSnapshot s) {
            return new AccountFigures(s.getCurrency(), s.getTotalValue(), s.getCashAvailable(), s.getCashInPies(),
                    s.getCashReserved(), s.getInvestedValue(), s.getInvestedCost(), s.getRealisedPl(),
                    s.getUnrealisedPl(), s.getSyncedAt());
        }
    }

    public record AccountStatus(BrokerAccount account, Instant lastSyncedAt, Instant lastAttemptAt, String lastError,
                                int positions, AccountFigures figures) {
    }

    public record Unmapped(String ticker, String name, String isin) {
    }

    public record Status(boolean configured, boolean running, List<AccountStatus> accounts, List<Unmapped> unmapped) {
    }

    @GetMapping("/status")
    public Status status() {
        List<AccountStatus> accounts = client.accounts().stream().map(account -> {
            var cursor = cursors.findByProviderAndCompanyId(HoldingsWriter.cursorName(account), null);
            return new AccountStatus(account,
                    cursor.map(ProviderCursor::getLastSuccessAt).orElse(null),
                    cursor.map(ProviderCursor::getLastFetchedAt).orElse(null),
                    cursor.map(ProviderCursor::getLastError).orElse(null),
                    positions.findByAccount(account).size(),
                    snapshots.findById(account).map(AccountFigures::from).orElse(null));
        }).toList();
        Set<String> held = positions.findAll().stream().map(BrokerPosition::getBrokerTicker).collect(Collectors.toSet());
        List<Unmapped> unmapped = instruments.findByCompanyIdIsNull().stream()
                .filter(i -> held.contains(i.getBrokerTicker()))
                .map(i -> new Unmapped(i.getBrokerTicker(), i.getName(), i.getIsin()))
                .toList();
        return new Status(sync.isConfigured(), sync.isRunning(), accounts, unmapped);
    }

    /** Starts a sync in the background, retrying unmatched instruments; poll /status for the result. */
    @PostMapping("/sync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> syncNow() {
        if (!sync.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Trading 212 is not set up: add T212_ISA_API_KEY and T212_ISA_API_SECRET to .env");
        }
        if (sync.isRunning()) {
            return Map.of("status", "running");
        }
        executor.execute(() -> sync.sync(true));
        return Map.of("status", "started");
    }
}
