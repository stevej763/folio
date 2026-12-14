package app.folio.trading212;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import app.folio.ingest.ProviderCursor;
import app.folio.ingest.ProviderCursorRepository;
import app.folio.market.Symbols;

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
    private final HistorySyncService history;
    private final BrokerOrderRepository orderRepository;
    private final BrokerDividendRepository dividendRepository;

    public Trading212Controller(Trading212SyncService sync, Trading212Client client, ProviderCursorRepository cursors,
                                BrokerPositionRepository positions, BrokerInstrumentRepository instruments,
                                BrokerAccountSnapshotRepository snapshots, HistorySyncService history,
                                BrokerOrderRepository orderRepository, BrokerDividendRepository dividendRepository,
                                @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.sync = sync;
        this.client = client;
        this.cursors = cursors;
        this.positions = positions;
        this.instruments = instruments;
        this.executor = executor;
        this.snapshots = snapshots;
        this.history = history;
        this.orderRepository = orderRepository;
        this.dividendRepository = dividendRepository;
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
                                int positions, AccountFigures figures, HistorySyncService.KindStatus orders,
                                HistorySyncService.KindStatus dividends, HistorySyncService.KindStatus transactions) {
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
                    snapshots.findById(account).map(AccountFigures::from).orElse(null),
                    history.status(account, HistorySyncService.Kind.ORDERS),
                    history.status(account, HistorySyncService.Kind.DIVIDENDS),
                    history.status(account, HistorySyncService.Kind.TRANSACTIONS));
        }).toList();
        Set<String> held = positions.findAll().stream().map(BrokerPosition::getBrokerTicker).collect(Collectors.toSet());
        List<Unmapped> unmapped = instruments.findByCompanyIdIsNull().stream()
                .filter(i -> held.contains(i.getBrokerTicker()))
                .map(i -> new Unmapped(i.getBrokerTicker(), i.getName(), i.getIsin()))
                .toList();
        return new Status(sync.isConfigured(), sync.isRunning() || history.isRunning(), accounts, unmapped);
    }

    /** Starts a holdings sync and then a history sync in the background; poll /status for the result. */
    @PostMapping("/sync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> syncNow() {
        if (!sync.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Trading 212 is not set up: add T212_ISA_API_KEY and T212_ISA_API_SECRET to .env");
        }
        if (sync.isRunning() || history.isRunning()) {
            return Map.of("status", "running");
        }
        executor.execute(() -> {
            sync.sync(true);
            history.sync();
        });
        return Map.of("status", "started");
    }

    /** Filled orders, newest first: for one company when {@code symbol} is given, else the latest 100. */
    @GetMapping("/orders")
    public List<HistoryDtos.OrderDto> orders(@RequestParam(required = false) String symbol) {
        List<BrokerOrder> found = symbol == null || symbol.isBlank()
                ? orderRepository.findTop100ByOrderByFilledAtDesc()
                : orderRepository.findBySymbolOrderByFilledAtDesc(Symbols.parse(symbol).symbol());
        return found.stream().map(HistoryDtos.OrderDto::from).toList();
    }

    /** Dividends paid, newest first: for one company when {@code symbol} is given, else all. */
    @GetMapping("/dividends")
    public List<HistoryDtos.DividendDto> dividends(@RequestParam(required = false) String symbol) {
        List<BrokerDividend> found = symbol == null || symbol.isBlank()
                ? dividendRepository.findAllByOrderByPaidOnDesc()
                : dividendRepository.findBySymbolOrderByPaidOnDesc(Symbols.parse(symbol).symbol());
        return found.stream().map(HistoryDtos.DividendDto::from).toList();
    }

    @GetMapping("/dividends/summary")
    public List<HistoryDtos.DividendSummary> dividendSummary() {
        return HistoryDtos.summarise(dividendRepository.findAll(), Instant.now());
    }
}
