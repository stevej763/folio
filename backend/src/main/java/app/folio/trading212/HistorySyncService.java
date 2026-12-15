package app.folio.trading212;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import app.folio.company.Company;
import app.folio.company.CompanyRepository;
import app.folio.ingest.ProviderCursor;
import app.folio.ingest.ProviderCursorRepository;
import app.folio.market.Symbols.ParsedSymbol;
import app.folio.trading212.BrokerOrder.Side;
import app.folio.trading212.Trading212Models.Dividend;
import app.folio.trading212.Trading212Models.Fill;
import app.folio.trading212.Trading212Models.HistoricalOrder;
import app.folio.trading212.Trading212Models.Order;
import app.folio.trading212.Trading212Models.Page;
import app.folio.trading212.Trading212Models.Transaction;

/**
 * Copies filled orders, paid dividends and cash movements (deposits, withdrawals) from Trading 212. Pages come newest first, so once a full
 * backfill has completed, a run stops at the first page with nothing new. Until then (first run, or one
 * cut short by an error) it walks every page.
 */
@Service
public class HistorySyncService {

    private static final Logger log = LoggerFactory.getLogger(HistorySyncService.class);
    /** 200 pages of 50 is 10,000 items, far beyond a personal account: a guard against paging forever. */
    static final int MAX_PAGES = 200;

    private final Trading212Client client;
    private final BrokerOrderRepository orders;
    private final BrokerDividendRepository dividends;
    private final BrokerTransactionRepository transactions;
    private final BrokerInstrumentRepository instruments;
    private final BrokerAccountSnapshotRepository snapshots;
    private final CompanyRepository companies;
    private final ProviderCursorRepository cursors;
    private final Trading212Metrics metrics;
    private final Clock clock = Clock.systemUTC();
    private final ReentrantLock lock = new ReentrantLock();

    public HistorySyncService(Trading212Client client, BrokerOrderRepository orders,
                              BrokerDividendRepository dividends, BrokerTransactionRepository transactions,
                              BrokerInstrumentRepository instruments,
                              BrokerAccountSnapshotRepository snapshots, CompanyRepository companies,
                              ProviderCursorRepository cursors, Trading212Metrics metrics) {
        this.client = client;
        this.orders = orders;
        this.dividends = dividends;
        this.transactions = transactions;
        this.instruments = instruments;
        this.snapshots = snapshots;
        this.companies = companies;
        this.cursors = cursors;
        this.metrics = metrics;
    }

    public enum Kind {
        ORDERS, DIVIDENDS, TRANSACTIONS;

        String cursorName(BrokerAccount account) {
            return HoldingsWriter.cursorName(account) + "-" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record Result(int orders, int dividends, int transactions, List<String> errors) {
    }

    public boolean isRunning() {
        return lock.isLocked();
    }

    /** Syncs every kind for every configured account; skipped if a history sync is already running. */
    public Result sync() {
        if (!client.isConfigured() || !lock.tryLock()) {
            return new Result(0, 0, 0, List.of());
        }
        try {
            Map<String, String> symbols = new HashMap<>();
            int newOrders = 0;
            int newDividends = 0;
            int newTransactions = 0;
            List<String> errors = new ArrayList<>();
            for (BrokerAccount account : client.accounts()) {
                try {
                    newOrders += syncOrders(account, symbols);
                } catch (RuntimeException e) {
                    errors.add(fail(account, Kind.ORDERS, e));
                }
                try {
                    newDividends += syncDividends(account, symbols);
                } catch (RuntimeException e) {
                    errors.add(fail(account, Kind.DIVIDENDS, e));
                }
                try {
                    newTransactions += syncTransactions(account);
                } catch (RuntimeException e) {
                    errors.add(fail(account, Kind.TRANSACTIONS, e));
                }
            }
            if (newOrders > 0 || newDividends > 0 || newTransactions > 0) {
                log.info("Trading 212 history: {} new orders, {} new dividends, {} new cash movements",
                        newOrders, newDividends, newTransactions);
            }
            return new Result(newOrders, newDividends, newTransactions, errors);
        } finally {
            lock.unlock();
        }
    }

    private int syncOrders(BrokerAccount account, Map<String, String> symbols) {
        boolean backfilled = backfilled(account, Kind.ORDERS);
        int added = 0;
        String next = null;
        int pages = 0;
        do {
            Page<HistoricalOrder> page = client.orders(account, next);
            List<BrokerOrder> filled = new ArrayList<>();
            for (HistoricalOrder h : items(page)) {
                BrokerOrder order = toOrder(account, h, symbols);
                if (order != null) {
                    filled.add(order);
                }
            }
            Set<Long> existing = filled.isEmpty() ? Set.of()
                    : orders.findExistingIds(account, filled.stream().map(BrokerOrder::getOrderId).toList());
            List<BrokerOrder> fresh = filled.stream().filter(o -> !existing.contains(o.getOrderId())).toList();
            orders.saveAll(fresh);
            added += fresh.size();
            if (backfilled && !items(page).isEmpty() && fresh.isEmpty()) {
                break;   // caught up with what's stored
            }
            next = page.nextPagePath();
        } while (next != null && ++pages < MAX_PAGES);
        succeed(account, Kind.ORDERS);
        return added;
    }

    private int syncDividends(BrokerAccount account, Map<String, String> symbols) {
        boolean backfilled = backfilled(account, Kind.DIVIDENDS);
        String fallbackCurrency = snapshots.findById(account).map(BrokerAccountSnapshot::getCurrency).orElse(null);
        int added = 0;
        String next = null;
        int pages = 0;
        do {
            Page<Dividend> page = client.dividends(account, next);
            List<BrokerDividend> paid = new ArrayList<>();
            for (Dividend d : items(page)) {
                BrokerDividend dividend = toDividend(account, d, fallbackCurrency, symbols);
                if (dividend != null) {
                    paid.add(dividend);
                }
            }
            Set<String> existing = paid.isEmpty() ? Set.of()
                    : dividends.findExistingReferences(account, paid.stream().map(BrokerDividend::getReference).toList());
            List<BrokerDividend> fresh = paid.stream().filter(d -> !existing.contains(d.getReference())).toList();
            dividends.saveAll(fresh);
            added += fresh.size();
            if (backfilled && !items(page).isEmpty() && fresh.isEmpty()) {
                break;
            }
            next = page.nextPagePath();
        } while (next != null && ++pages < MAX_PAGES);
        succeed(account, Kind.DIVIDENDS);
        return added;
    }

    private int syncTransactions(BrokerAccount account) {
        boolean backfilled = backfilled(account, Kind.TRANSACTIONS);
        String fallbackCurrency = snapshots.findById(account).map(BrokerAccountSnapshot::getCurrency).orElse(null);
        int added = 0;
        String next = null;
        int pages = 0;
        do {
            Page<Transaction> page = client.transactions(account, next);
            List<BrokerTransaction> moved = new ArrayList<>();
            for (Transaction t : items(page)) {
                BrokerTransaction tx = toTransaction(account, t, fallbackCurrency);
                if (tx != null) {
                    moved.add(tx);
                }
            }
            Set<String> existing = moved.isEmpty() ? Set.of()
                    : transactions.findExistingReferences(account, moved.stream().map(BrokerTransaction::getReference).toList());
            List<BrokerTransaction> fresh = moved.stream().filter(t -> !existing.contains(t.getReference())).toList();
            transactions.saveAll(fresh);
            added += fresh.size();
            if (backfilled && !items(page).isEmpty() && fresh.isEmpty()) {
                break;
            }
            next = page == null ? null : page.nextPagePath();
        } while (next != null && ++pages < MAX_PAGES);
        succeed(account, Kind.TRANSACTIONS);
        return added;
    }

    private static BrokerTransaction toTransaction(BrokerAccount account, Transaction t, String fallbackCurrency) {
        if (t.type() == null || t.amount() == null || t.dateTime() == null) {
            return null;
        }
        String currency = t.currency() != null ? t.currency() : fallbackCurrency;
        if (currency == null) {
            // Skipping it would mark the backfill done without it: fail, and retry once holdings have synced.
            throw new IllegalStateException("account currency not known yet (holdings not synced)");
        }
        String reference = t.reference() != null && !t.reference().isBlank() ? t.reference()
                : t.type() + "@" + t.dateTime() + "=" + t.amount().stripTrailingZeros().toPlainString();
        return new BrokerTransaction(account, reference, t.type(), t.amount(), currency, t.dateTime());
    }

    /** Only executed orders are kept; cancelled and rejected ones have no fill. */
    private BrokerOrder toOrder(BrokerAccount account, HistoricalOrder h, Map<String, String> symbols) {
        Order o = h.order();
        Fill f = h.fill();
        if (o == null || o.id() == null || f == null) {
            return null;
        }
        BigDecimal quantity = f.quantity() != null ? f.quantity() : o.filledQuantity();
        String ticker = o.ticker() != null ? o.ticker() : o.instrument() == null ? null : o.instrument().ticker();
        if (quantity == null || quantity.signum() == 0 || ticker == null) {
            return null;
        }
        Side side = "SELL".equalsIgnoreCase(o.side()) || (o.side() == null && quantity.signum() < 0) ? Side.SELL : Side.BUY;
        Instant filledAt = f.filledAt() != null ? f.filledAt() : o.createdAt();
        if (filledAt == null) {
            return null;
        }
        var wallet = f.walletImpact();
        String priceCurrency = o.instrument() != null && o.instrument().currency() != null
                ? o.instrument().currency() : o.currency();
        return new BrokerOrder(account, o.id(), ticker, symbolFor(ticker, symbols),
                o.instrument() == null ? null : o.instrument().name(),
                o.instrument() == null ? null : o.instrument().isin(),
                side, o.type(), quantity.abs(), f.price(), priceCurrency, filledAt,
                wallet == null ? null : wallet.currency(),
                wallet == null || wallet.netValue() == null ? null : wallet.netValue().abs(),
                wallet == null ? null : wallet.realisedProfitLoss(),
                wallet == null ? null : fees(wallet.taxes()),
                wallet == null ? null : wallet.fxRate());
    }

    private BrokerDividend toDividend(BrokerAccount account, Dividend d, String fallbackCurrency,
                                      Map<String, String> symbols) {
        String ticker = d.ticker() != null ? d.ticker() : d.instrument() == null ? null : d.instrument().ticker();
        String currency = d.currency() != null ? d.currency() : fallbackCurrency;
        if (ticker == null || d.amount() == null || d.paidOn() == null || currency == null) {
            return null;
        }
        String reference = d.reference() != null && !d.reference().isBlank() ? d.reference()
                : ticker + "@" + d.paidOn() + "=" + d.amount().stripTrailingZeros().toPlainString();
        String tickerCurrency = d.tickerCurrency() != null ? d.tickerCurrency()
                : d.instrument() == null ? null : d.instrument().currency();
        return new BrokerDividend(account, reference, ticker, symbolFor(ticker, symbols),
                d.instrument() == null ? null : d.instrument().name(),
                d.amount(), currency, d.grossAmountPerShare(), tickerCurrency, d.quantity(), d.paidOn(), d.type());
    }

    /** The app's symbol for a T212 ticker: from the stored mapping if there is one, else from the ticker itself. */
    private String symbolFor(String ticker, Map<String, String> cache) {
        return cache.computeIfAbsent(ticker, t -> instruments.findById(t)
                .map(BrokerInstrument::getCompanyId)
                .flatMap(companies::findById)
                .map(Company::getSymbol)
                .orElseGet(() -> Trading212Symbols.toSymbol(t).map(ParsedSymbol::symbol).orElse(null)));
    }

    /** Sum of the charges on a fill. Each is expected to be an object with a numeric {@code quantity}. */
    static BigDecimal fees(Object taxes) {
        if (!(taxes instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Object tax : list) {
            if (tax instanceof Map<?, ?> m && m.get("quantity") != null) {
                try {
                    total = total.add(new BigDecimal(m.get("quantity").toString()).abs());
                } catch (NumberFormatException e) {
                    // not a number: ignore this charge
                }
            }
        }
        return total;
    }

    private static <T> List<T> items(Page<T> page) {
        return page == null || page.items() == null ? List.of() : page.items();
    }

    private boolean backfilled(BrokerAccount account, Kind kind) {
        return cursors.findByProviderAndCompanyId(kind.cursorName(account), null)
                .map(ProviderCursor::getLastSuccessAt).isPresent();
    }

    private void succeed(BrokerAccount account, Kind kind) {
        ProviderCursor cursor = cursor(account, kind);
        cursor.recordSuccess(clock.instant());
        cursors.save(cursor);
        metrics.sync(kind.name().toLowerCase(java.util.Locale.ROOT), Trading212Metrics.Outcome.SUCCESS);
    }

    private String fail(BrokerAccount account, Kind kind, RuntimeException e) {
        String error = Trading212SyncService.describe(e);
        log.warn("Trading 212 {} {} sync failed: {}", account, kind.name().toLowerCase(java.util.Locale.ROOT), error);
        ProviderCursor cursor = cursor(account, kind);
        cursor.recordFailure(clock.instant(), error);
        cursors.save(cursor);
        metrics.sync(kind.name().toLowerCase(java.util.Locale.ROOT), Trading212Metrics.Outcome.FAILED);
        return account + " " + kind.name().toLowerCase(java.util.Locale.ROOT) + ": " + error;
    }

    private ProviderCursor cursor(BrokerAccount account, Kind kind) {
        String name = kind.cursorName(account);
        return cursors.findByProviderAndCompanyId(name, null)
                .orElseGet(() -> cursors.save(new ProviderCursor(name, null)));
    }

    /** Last sync time, last error and the number stored, for the status page. */
    public record KindStatus(Instant lastSyncedAt, String lastError, long count) {
    }

    public KindStatus status(BrokerAccount account, Kind kind) {
        var cursor = cursors.findByProviderAndCompanyId(kind.cursorName(account), null);
        long count = switch (kind) {
            case ORDERS -> orders.countByAccount(account);
            case DIVIDENDS -> dividends.countByAccount(account);
            case TRANSACTIONS -> transactions.countByAccount(account);
        };
        return new KindStatus(cursor.map(ProviderCursor::getLastSuccessAt).orElse(null),
                cursor.map(ProviderCursor::getLastError).orElse(null), count);
    }
}
