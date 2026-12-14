package app.folio.portfolio;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.folio.company.AssetType;
import app.folio.company.Company;
import app.folio.market.Currencies;
import app.folio.market.FxService;
import app.folio.market.Market;
import app.folio.market.Quote;
import app.folio.market.QuoteService;
import app.folio.trading212.BrokerPosition;
import app.folio.trading212.BrokerPositionRepository;
import app.folio.watchlist.WatchlistItem;
import app.folio.watchlist.WatchlistRepository;
import app.folio.watchlist.WatchlistStatus;

/**
 * Values owned holdings in their own currency and in GBP. London prices arrive in pence, so all
 * arithmetic is done in major currencies (GBP, USD, ...). Fields are null when a price or FX rate
 * is unavailable, rather than guessed.
 */
@Service
public class PortfolioService {

    private final WatchlistRepository watchlist;
    private final QuoteService quotes;
    private final FxService fx;
    private final BrokerPositionRepository positions;

    public PortfolioService(WatchlistRepository watchlist, QuoteService quotes, FxService fx,
                            BrokerPositionRepository positions) {
        this.watchlist = watchlist;
        this.quotes = quotes;
        this.fx = fx;
        this.positions = positions;
    }

    /** One holding. "Native" amounts are in {@code currency}, the listing's major currency. */
    /** {@code assetType} is null until the company is classified. */
    public record Holding(String symbol, String name, Market market, AssetType assetType, BigDecimal shares,
                          BigDecimal price, String priceCurrency, BigDecimal dayChangePercent,
                          String currency, BigDecimal value, BigDecimal cost, BigDecimal gain, BigDecimal gainPercent,
                          BigDecimal valueGbp, BigDecimal costGbp, BigDecimal gainGbp) {
    }

    public record Totals(BigDecimal valueGbp, BigDecimal costGbp, BigDecimal gainGbp, BigDecimal gainPercent,
                         boolean complete) {
    }

    /** {@code pricesPending}: some prices are still being fetched, so asking again soon will fill them in. */
    public record Portfolio(List<Holding> holdings, Totals totals, LocalDate fxDate, boolean pricesPending) {
    }

    @Transactional(readOnly = true)
    public Portfolio portfolio() {
        List<Holding> holdings = new ArrayList<>();
        boolean pricesPending = false;
        Map<Long, Quote> brokerPrices = brokerPrices();
        for (WatchlistItem item : watchlist.findAllWithCompany()) {
            if (item.getStatus() == WatchlistStatus.OWNED && item.getShares() != null && item.getShares().signum() > 0) {
                holdings.add(holding(item, brokerPrices));
                pricesPending |= quotes.isPending(item.getCompany().parsedSymbol());
            }
        }
        return new Portfolio(holdings, totals(holdings), fx.rates().map(FxService.Rates::date).orElse(null),
                pricesPending);
    }

    /**
     * Trading 212's price for each company, from the last positions sync (the latest one if several
     * accounts hold it). Used until a live quote arrives; it has no day change.
     */
    private Map<Long, Quote> brokerPrices() {
        BinaryOperator<BrokerPosition> latest = BinaryOperator.maxBy(Comparator.comparing(BrokerPosition::getSyncedAt));
        return positions.findAll().stream()
                .filter(p -> p.getCompanyId() != null && p.getCurrentPrice() != null
                        && Currencies.normalize(p.getPriceCurrency()) != null)
                .collect(Collectors.toMap(BrokerPosition::getCompanyId, p -> p, latest))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> {
                    BrokerPosition p = e.getValue();
                    return new Quote(p.getBrokerTicker(), p.getCurrentPrice(), Currencies.normalize(p.getPriceCurrency()),
                            null, null, null, p.getSyncedAt(), "trading212");
                }));
    }

    private Holding holding(WatchlistItem item, Map<Long, Quote> brokerPrices) {
        Company company = item.getCompany();
        BigDecimal shares = item.getShares();
        String currency = Currencies.major(company.getCurrency());
        // Never waits for a price provider: a missing price is fetched in the background (see pricesPending).
        Optional<Quote> quote = quotes.cachedQuote(company.parsedSymbol())
                .or(() -> Optional.ofNullable(brokerPrices.get(company.getId())));

        BigDecimal value = quote.map(q -> shares.multiply(Currencies.toMajor(q.price(), q.currency()))).orElse(null);
        BigDecimal cost = costInListingCurrency(item, currency).map(shares::multiply).orElse(null);
        BigDecimal gain = value != null && cost != null ? value.subtract(cost) : null;

        BigDecimal valueGbp = value == null ? null : fx.toGbp(value, currency).orElse(null);
        BigDecimal costGbp = cost == null ? null : fx.toGbp(cost, currency).orElse(null);
        BigDecimal gainGbp = valueGbp != null && costGbp != null ? valueGbp.subtract(costGbp) : null;

        return new Holding(company.getSymbol(), company.getName(), company.getMarket(), company.getAssetType(), shares,
                quote.map(Quote::price).orElse(null), quote.map(Quote::currency).orElse(null),
                quote.map(Quote::changePercent).orElse(null),
                currency, money(value), money(cost), money(gain), percent(gain, cost),
                money(valueGbp), money(costGbp), money(gainGbp));
    }

    /** Average cost per share converted to the listing's major currency (e.g. pence -> pounds, GBP -> USD). */
    private Optional<BigDecimal> costInListingCurrency(WatchlistItem item, String listingCurrency) {
        if (item.getCostBasis() == null) {
            return Optional.empty();
        }
        String costCurrency = item.getCostBasisCurrency();
        BigDecimal major = Currencies.toMajor(item.getCostBasis(), costCurrency);
        return fx.convert(major, Currencies.major(costCurrency), listingCurrency);
    }

    private static Totals totals(List<Holding> holdings) {
        BigDecimal value = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        boolean complete = true;
        for (Holding h : holdings) {
            if (h.valueGbp() == null || h.costGbp() == null) {
                complete = false;
            }
            if (h.valueGbp() != null) {
                value = value.add(h.valueGbp());
            }
            if (h.costGbp() != null) {
                cost = cost.add(h.costGbp());
            }
        }
        BigDecimal gain = value.subtract(cost);
        return new Totals(money(value), money(cost), money(gain), complete ? percent(gain, cost) : null, complete);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal percent(BigDecimal gain, BigDecimal cost) {
        if (gain == null || cost == null || cost.signum() == 0) {
            return null;
        }
        return gain.multiply(BigDecimal.valueOf(100)).divide(cost, MathContext.DECIMAL64).setScale(2, RoundingMode.HALF_UP);
    }
}
