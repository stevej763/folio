package app.folio.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import app.folio.company.AssetType;
import app.folio.company.Company;
import app.folio.market.FxService;
import app.folio.market.Market;
import app.folio.market.Quote;
import app.folio.market.QuoteService;
import app.folio.market.Symbols;
import app.folio.trading212.BrokerAccount;
import app.folio.trading212.BrokerPosition;
import app.folio.trading212.BrokerPositionRepository;
import app.folio.watchlist.WatchlistItem;
import app.folio.watchlist.WatchlistRepository;
import app.folio.watchlist.WatchlistStatus;

class PortfolioServiceTest {

    /** 1 GBP = 1.25 USD keeps the expected numbers readable. */
    private static final BigDecimal USD_PER_GBP = new BigDecimal("1.25");

    private final WatchlistRepository watchlist = mock(WatchlistRepository.class);
    private final QuoteService quotes = mock(QuoteService.class);
    private final FxService fx = mock(FxService.class);
    private final BrokerPositionRepository positions = mock(BrokerPositionRepository.class);
    private final PortfolioService service = new PortfolioService(watchlist, quotes, fx, positions);

    @BeforeEach
    void fakeFx() {
        when(fx.rates()).thenReturn(Optional.of(new FxService.Rates(LocalDate.of(2026, 12, 11),
                Map.of("GBP", BigDecimal.ONE, "USD", USD_PER_GBP))));
        when(fx.convert(any(), anyString(), anyString())).thenAnswer(inv -> {
            BigDecimal amount = inv.getArgument(0);
            String from = inv.getArgument(1);
            String to = inv.getArgument(2);
            if (from.equals(to)) {
                return Optional.of(amount);
            }
            return Optional.of(from.equals("GBP") ? amount.multiply(USD_PER_GBP)
                    : amount.divide(USD_PER_GBP, MathContext.DECIMAL64));
        });
        when(fx.toGbp(any(), anyString())).thenAnswer(inv -> fx.convert(inv.getArgument(0), inv.getArgument(1), "GBP"));
    }

    @Test
    void valuesLondonHoldingInPoundsAndUsHoldingInBothCurrencies() {
        Company vodafone = new Company(Symbols.parse("VOD.L"), "Vodafone Group Public Limited Company", "GBX");
        WatchlistItem vod = new WatchlistItem(vodafone);
        vod.update(WatchlistStatus.OWNED, new BigDecimal("1000"), new BigDecimal("100"), "GBX", null);

        Company apple = new Company(Symbols.parse("AAPL"), "Apple Inc.", "USD");
        apple.setAssetType(AssetType.STOCK);
        WatchlistItem aapl = new WatchlistItem(apple);
        // Cost recorded in pounds although the shares trade in dollars.
        aapl.update(WatchlistStatus.OWNED, new BigDecimal("10"), new BigDecimal("240"), "GBP", null);

        Company lloyds = new Company(Symbols.parse("LLOY.L"), "Lloyds Banking Group plc", "GBX");
        WatchlistItem watching = new WatchlistItem(lloyds);
        watching.update(WatchlistStatus.WATCHING, null, null, null, null);

        when(watchlist.findAllWithCompany()).thenReturn(List.of(vod, aapl, watching));
        when(quotes.cachedQuote(Symbols.parse("VOD.L"))).thenReturn(Optional.of(quote("VOD.L", "115.5", "GBX")));
        when(quotes.cachedQuote(Symbols.parse("AAPL"))).thenReturn(Optional.of(quote("AAPL", "338.65", "USD")));

        PortfolioService.Portfolio portfolio = service.portfolio();

        assertThat(portfolio.holdings()).hasSize(2);
        var v = portfolio.holdings().get(0);
        assertThat(v.currency()).isEqualTo("GBP");
        assertThat(v.price()).isEqualByComparingTo("115.5");
        assertThat(v.priceCurrency()).isEqualTo("GBX");
        assertThat(v.value()).isEqualByComparingTo("1155.00");
        assertThat(v.cost()).isEqualByComparingTo("1000.00");
        assertThat(v.gainPercent()).isEqualByComparingTo("15.50");
        assertThat(v.valueGbp()).isEqualByComparingTo("1155.00");
        assertThat(v.market()).isEqualTo(Market.UK);
        assertThat(v.assetType()).isNull();   // not classified yet

        var a = portfolio.holdings().get(1);
        assertThat(a.currency()).isEqualTo("USD");
        assertThat(a.market()).isEqualTo(Market.US);
        assertThat(a.assetType()).isEqualTo(AssetType.STOCK);
        assertThat(a.value()).isEqualByComparingTo("3386.50");
        assertThat(a.cost()).isEqualByComparingTo("3000.00");
        assertThat(a.gain()).isEqualByComparingTo("386.50");
        assertThat(a.valueGbp()).isEqualByComparingTo("2709.20");
        assertThat(a.costGbp()).isEqualByComparingTo("2400.00");

        assertThat(portfolio.totals().valueGbp()).isEqualByComparingTo("3864.20");
        assertThat(portfolio.totals().costGbp()).isEqualByComparingTo("3400.00");
        assertThat(portfolio.totals().gainGbp()).isEqualByComparingTo("464.20");
        assertThat(portfolio.totals().gainPercent()).isEqualByComparingTo("13.65");
        assertThat(portfolio.totals().complete()).isTrue();
        assertThat(portfolio.fxDate()).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(portfolio.pricesPending()).isFalse();
    }

    @Test
    void missingPriceLeavesValueNullAndTotalsIncomplete() {
        Company vodafone = new Company(Symbols.parse("VOD.L"), "Vodafone", "GBX");
        WatchlistItem vod = new WatchlistItem(vodafone);
        vod.update(WatchlistStatus.OWNED, new BigDecimal("10"), new BigDecimal("100"), "GBX", null);
        when(watchlist.findAllWithCompany()).thenReturn(List.of(vod));
        when(quotes.cachedQuote(any())).thenReturn(Optional.empty());

        var portfolio = service.portfolio();

        assertThat(portfolio.holdings().getFirst().value()).isNull();
        assertThat(portfolio.holdings().getFirst().cost()).isEqualByComparingTo("10.00");
        assertThat(portfolio.totals().complete()).isFalse();
        assertThat(portfolio.totals().gainPercent()).isNull();
        assertThat(portfolio.pricesPending()).isFalse();
    }

    @Test
    void reportsPricesStillBeingFetched() {
        Company vodafone = new Company(Symbols.parse("VOD.L"), "Vodafone", "GBX");
        WatchlistItem vod = new WatchlistItem(vodafone);
        vod.update(WatchlistStatus.OWNED, new BigDecimal("10"), new BigDecimal("100"), "GBX", null);
        when(watchlist.findAllWithCompany()).thenReturn(List.of(vod));
        when(quotes.cachedQuote(any())).thenReturn(Optional.empty());
        when(quotes.isPending(Symbols.parse("VOD.L"))).thenReturn(true);

        var portfolio = service.portfolio();

        assertThat(portfolio.holdings().getFirst().price()).isNull();
        assertThat(portfolio.pricesPending()).isTrue();
    }

    private static Quote quote(String symbol, String price, String currency) {
        return new Quote(symbol, new BigDecimal(price), currency, null, null, null, Instant.now(), "test");
    }

    @Test
    void usesTrading212PriceUntilALiveQuoteArrives() {
        Company vodafone = new Company(Symbols.parse("VOD.L"), "Vodafone", "GBX");
        ReflectionTestUtils.setField(vodafone, "id", 7L);
        WatchlistItem vod = new WatchlistItem(vodafone);
        vod.update(WatchlistStatus.OWNED, new BigDecimal("1000"), new BigDecimal("100"), "GBX", null);
        when(watchlist.findAllWithCompany()).thenReturn(List.of(vod));
        when(quotes.cachedQuote(any())).thenReturn(Optional.empty());
        when(quotes.isPending(Symbols.parse("VOD.L"))).thenReturn(true);
        when(positions.findAll()).thenReturn(List.of(new BrokerPosition(BrokerAccount.values()[0], "VOD_UK_EQ", 7L,
                new BigDecimal("1000"), null, new BigDecimal("100"), new BigDecimal("112"), "GBX", "GBP",
                null, null, null, null, null, Instant.now())));

        var portfolio = service.portfolio();

        var v = portfolio.holdings().getFirst();
        assertThat(v.price()).isEqualByComparingTo("112");
        assertThat(v.valueGbp()).isEqualByComparingTo("1120.00");
        assertThat(v.dayChangePercent()).isNull();
        assertThat(portfolio.totals().complete()).isTrue();
        assertThat(portfolio.pricesPending()).isTrue();
    }
}
