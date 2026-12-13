package app.newstracker.trading212;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import app.newstracker.company.Company;
import app.newstracker.company.CompanyRepository;
import app.newstracker.ingest.ProviderCursor;
import app.newstracker.ingest.ProviderCursorRepository;
import app.newstracker.market.Currencies;
import app.newstracker.trading212.Trading212Models.AccountSummary;
import app.newstracker.trading212.Trading212Models.Position;
import app.newstracker.watchlist.WatchlistItem;
import app.newstracker.watchlist.WatchlistItemAdded;
import app.newstracker.watchlist.WatchlistRepository;
import app.newstracker.watchlist.WatchlistStatus;

/**
 * Writes a Trading 212 sync to the database in one transaction: the per-account positions, then the
 * watchlist holdings combined across accounts. Accounts that failed this time keep their stored positions,
 * so their shares still count; holdings missing from the result are only treated as sold when every
 * account synced.
 */
@Component
public class HoldingsWriter {

    private static final Logger log = LoggerFactory.getLogger(HoldingsWriter.class);
    static final String CURSOR_PREFIX = "trading212-";

    private final BrokerPositionRepository positions;
    private final WatchlistRepository watchlist;
    private final CompanyRepository companies;
    private final ProviderCursorRepository cursors;
    private final ApplicationEventPublisher events;
    private final BrokerAccountSnapshotRepository snapshots;

    public HoldingsWriter(BrokerPositionRepository positions, WatchlistRepository watchlist,
                          CompanyRepository companies, ProviderCursorRepository cursors,
                          ApplicationEventPublisher events, BrokerAccountSnapshotRepository snapshots) {
        this.positions = positions;
        this.watchlist = watchlist;
        this.companies = companies;
        this.cursors = cursors;
        this.events = events;
        this.snapshots = snapshots;
    }

    /** A fetched position and the company it maps to (null if unmapped). */
    public record MappedPosition(Position position, Long companyId) {
    }

    /** What one account returned: its positions and, when T212 gave one, its account summary. */
    public record Fetched(List<MappedPosition> positions, AccountSummary summary) {
    }

    public record Outcome(int holdings, int added, int sold) {
    }

    @Transactional
    public Outcome apply(Map<BrokerAccount, Fetched> fetched, Set<BrokerAccount> configured,
                         boolean allAccountsSynced, Instant now) {
        for (BrokerAccount account : BrokerAccount.values()) {
            if (!configured.contains(account)) {
                positions.deleteByAccount(account);   // its key was removed: stop counting its shares
                snapshots.deleteById(account);
            }
        }
        for (var entry : fetched.entrySet()) {
            positions.deleteByAccount(entry.getKey());
            positions.flush();
            for (MappedPosition mapped : entry.getValue().positions()) {
                positions.save(toEntity(entry.getKey(), mapped, now));
            }
            AccountSummary summary = entry.getValue().summary();
            if (summary != null && summary.currency() != null) {
                BrokerAccountSnapshot snapshot = snapshots.findById(entry.getKey())
                        .orElseGet(() -> new BrokerAccountSnapshot(entry.getKey()));
                snapshot.update(summary, now);
                snapshots.save(snapshot);
            }
            cursor(entry.getKey()).recordSuccess(now);
        }

        Map<Long, List<BrokerPosition>> byCompany = new LinkedHashMap<>();
        for (BrokerPosition p : positions.findAll()) {
            if (p.getCompanyId() != null && p.getQuantity().signum() > 0) {
                byCompany.computeIfAbsent(p.getCompanyId(), id -> new ArrayList<>()).add(p);
            }
        }

        int added = 0;
        for (var entry : byCompany.entrySet()) {
            Company company = companies.getReferenceById(entry.getKey());
            Combined combined = combine(entry.getValue());
            WatchlistItem item = watchlist.findByCompanyId(entry.getKey()).orElse(null);
            boolean isNew = item == null;
            if (isNew) {
                item = new WatchlistItem(company);
            }
            item.syncHolding(combined.shares(), combined.averageCost(), combined.currency(), now);
            if (isNew) {
                watchlist.save(item);
                events.publishEvent(new WatchlistItemAdded(entry.getKey()));
                added++;
            }
        }

        int sold = 0;
        if (allAccountsSynced) {
            Set<Long> held = new HashSet<>(byCompany.keySet());
            for (WatchlistItem item : watchlist.findAllWithCompany()) {
                if (item.getStatus() == WatchlistStatus.OWNED && !held.contains(item.getCompany().getId())) {
                    item.revertToWatching(now);
                    sold++;
                }
            }
        }
        return new Outcome(byCompany.size(), added, sold);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(BrokerAccount account, String error, Instant now) {
        cursor(account).recordFailure(now, error);
    }

    public static String cursorName(BrokerAccount account) {
        return CURSOR_PREFIX + account.name().toLowerCase(java.util.Locale.ROOT);
    }

    private ProviderCursor cursor(BrokerAccount account) {
        String name = cursorName(account);
        return cursors.findByProviderAndCompanyId(name, null)
                .orElseGet(() -> cursors.save(new ProviderCursor(name, null)));
    }

    private record Combined(BigDecimal shares, BigDecimal averageCost, String currency) {
    }

    /**
     * Total shares and the quantity-weighted average price paid. Prices in pence and pounds are combined in
     * pounds; any other mix of currencies (or a missing price) leaves the cost unknown.
     */
    private static Combined combine(List<BrokerPosition> held) {
        BigDecimal shares = held.stream().map(BrokerPosition::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        Set<String> currencies = new HashSet<>();
        held.forEach(p -> currencies.add(Currencies.normalize(p.getPriceCurrency())));
        boolean anyMissing = currencies.contains(null)
                || held.stream().anyMatch(p -> p.getAveragePrice() == null);

        String currency;
        if (anyMissing) {
            currency = null;
        } else if (currencies.size() == 1) {
            currency = currencies.iterator().next();
        } else if (currencies.stream().map(Currencies::major).distinct().count() == 1) {
            currency = Currencies.major(currencies.iterator().next());
        } else {
            currency = null;
        }
        if (currency == null) {
            log.warn("Unknown or mixed currencies for {}: cost left blank", held.getFirst().getBrokerTicker());
            return new Combined(scale(shares), null, null);
        }

        BigDecimal paid = BigDecimal.ZERO;
        for (BrokerPosition p : held) {
            BigDecimal price = Objects.equals(Currencies.normalize(p.getPriceCurrency()), currency)
                    ? p.getAveragePrice()
                    : Currencies.toMajor(p.getAveragePrice(), p.getPriceCurrency());
            paid = paid.add(price.multiply(p.getQuantity()));
        }
        BigDecimal average = shares.signum() == 0 ? null : paid.divide(shares, MathContext.DECIMAL64);
        return new Combined(scale(shares), average == null ? null : scale(average), currency);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(6, RoundingMode.HALF_UP);
    }

    private static BrokerPosition toEntity(BrokerAccount account, MappedPosition mapped, Instant now) {
        Position p = mapped.position();
        var wallet = p.walletImpact();
        return new BrokerPosition(account, p.instrument().ticker(), mapped.companyId(), p.quantity(),
                p.quantityInPies(), p.averagePricePaid(), p.currentPrice(), p.instrument().currency(),
                wallet == null ? null : wallet.currency(),
                wallet == null ? null : wallet.currentValue(),
                wallet == null ? null : wallet.totalCost(),
                wallet == null ? null : wallet.unrealizedProfitLoss(),
                wallet == null ? null : wallet.fxImpact(),
                p.createdAt(), now);
    }
}
