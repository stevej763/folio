package app.folio.trading212;

import static app.folio.TestCsrf.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpClientErrorException;

import app.folio.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import app.folio.company.CompanyRepository;
import app.folio.ingest.ProviderCursorRepository;
import app.folio.sec.SecClient.TickerEntry;
import app.folio.trading212.Trading212Models.AccountSummary;
import app.folio.trading212.Trading212Models.Cash;
import app.folio.trading212.Trading212Models.Instrument;
import app.folio.trading212.Trading212Models.Investments;
import app.folio.trading212.Trading212Models.Position;
import app.folio.trading212.Trading212Models.WalletImpact;
import app.folio.trading212.Trading212SyncService.Result;
import app.folio.watchlist.WatchlistItem;
import app.folio.watchlist.WatchlistRepository;
import app.folio.watchlist.WatchlistSource;
import app.folio.watchlist.WatchlistStatus;
import app.folio.yahoo.YahooClient.ChartMeta;
import app.folio.yahoo.YahooClient.SearchQuote;

@WithMockUser
class Trading212SyncTest extends IntegrationTest {

    @Autowired
    Trading212SyncService sync;

    @Autowired
    WatchlistRepository watchlist;

    @Autowired
    CompanyRepository companies;

    @Autowired
    BrokerPositionRepository positions;

    @Autowired
    BrokerInstrumentRepository instruments;

    @Autowired
    ProviderCursorRepository cursors;

    @Autowired
    MockMvc mvc;

    @Autowired
    BrokerAccountSnapshotRepository snapshots;

    @Autowired
    BrokerOrderRepository orderRepository;

    @Autowired
    BrokerDividendRepository dividendRepository;

    @Autowired
    MeterRegistry registry;

    @BeforeEach
    void stubProviders() {
        when(trading212.isConfigured()).thenReturn(true);
        when(trading212.accounts()).thenReturn(List.of(BrokerAccount.ISA));
        when(yahoo.chart(anyString())).thenReturn(Optional.empty());
        when(yahoo.chart("VOD.L")).thenReturn(Optional.of(meta("VOD.L", "GBp", "Vodafone Group Plc")));
        when(yahoo.chart("AAPL")).thenReturn(Optional.of(meta("AAPL", "USD", "Apple Inc.")));
        when(gleif.findByLegalName(anyString(), anyString())).thenReturn(List.of());
        when(finnhub.isConfigured()).thenReturn(false);
        // The SEC directory is cached across tests: give it the same contents the watchlist tests expect.
        when(sec.companyTickers()).thenReturn(Map.of("0", new TickerEntry(320193, "AAPL", "Apple Inc.")));
    }

    @AfterEach
    void cleanUp() {
        positions.deleteAll();
        instruments.deleteAll();
        watchlist.deleteAll();
        companies.deleteAll();
        cursors.deleteAll();
        snapshots.deleteAll();
        orderRepository.deleteAll();
        dividendRepository.deleteAll();
    }

    @Test
    void newPositionsBecomeOwnedHoldings() {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(
                position("VODl_EQ", "GBX", "120.5", "71.2"),
                position("AAPL_US_EQ", "USD", "3", "180.50")));

        var result = sync.sync(false);

        assertThat(result.result()).isEqualTo(Result.SYNCED);
        assertThat(result.added()).isEqualTo(2);
        WatchlistItem vod = item("VOD.L");
        assertThat(vod.getStatus()).isEqualTo(WatchlistStatus.OWNED);
        assertThat(vod.getSource()).isEqualTo(WatchlistSource.TRADING212);
        assertThat(vod.getShares()).isEqualByComparingTo("120.5");
        assertThat(vod.getCostBasis()).isEqualByComparingTo("71.2");
        assertThat(vod.getCostBasisCurrency()).isEqualTo("GBX");
        assertThat(item("AAPL").getCostBasisCurrency()).isEqualTo("USD");
    }

    @Test
    void quantityChangesUpdateAndSalesRevertToWatchingKeepingNotes() {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(
                position("VODl_EQ", "GBX", "100", "70"), position("AAPL_US_EQ", "USD", "3", "180")));
        sync.sync(false);
        WatchlistItem apple = item("AAPL");
        apple.update(apple.getStatus(), apple.getShares(), apple.getCostBasis(), apple.getCostBasisCurrency(), "core");
        watchlist.save(apple);

        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(position("VODl_EQ", "GBX", "150", "72")));
        var result = sync.sync(false);

        assertThat(result.sold()).isEqualTo(1);
        assertThat(item("VOD.L").getShares()).isEqualByComparingTo("150");
        WatchlistItem sold = item("AAPL");
        assertThat(sold.getStatus()).isEqualTo(WatchlistStatus.WATCHING);
        assertThat(sold.getSource()).isEqualTo(WatchlistSource.MANUAL);
        assertThat(sold.getShares()).isNull();
        assertThat(sold.getNotes()).isEqualTo("core");
    }

    @Test
    void apiErrorLeavesHoldingsAlone() {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(position("VODl_EQ", "GBX", "100", "70")));
        double succeeded = syncs("success");
        double failed = syncs("failed");
        sync.sync(false);

        when(trading212.positions(BrokerAccount.ISA)).thenThrow(HttpClientErrorException.create(
                org.springframework.http.HttpStatus.UNAUTHORIZED, "Unauthorized", null, null, null));
        var result = sync.sync(false);

        assertThat(result.result()).isEqualTo(Result.FAILED);
        assertThat(result.errors()).singleElement().asString().contains("401");
        assertThat(syncs("success") - succeeded).isEqualTo(1);
        assertThat(syncs("failed") - failed).isEqualTo(1);
        assertThat(item("VOD.L").getStatus()).isEqualTo(WatchlistStatus.OWNED);
        assertThat(item("VOD.L").getShares()).isEqualByComparingTo("100");
    }

    private double syncs(String outcome) {
        return registry.get("folio.trading212.sync").tags("type", "holdings", "outcome", outcome).counter().count();
    }

    @Test
    void emptyPositionsAreNotTrustedWhileTheAccountShowsInvestments() {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(position("VODl_EQ", "GBX", "100", "70")));
        sync.sync(false);

        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of());
        when(trading212.accountSummary(BrokerAccount.ISA)).thenReturn(summary("71.00"));
        assertThat(sync.sync(false).result()).isEqualTo(Result.FAILED);
        assertThat(item("VOD.L").getStatus()).isEqualTo(WatchlistStatus.OWNED);

        when(trading212.accountSummary(BrokerAccount.ISA)).thenReturn(summary("0"));
        assertThat(sync.sync(false).sold()).isEqualTo(1);
        assertThat(item("VOD.L").getStatus()).isEqualTo(WatchlistStatus.WATCHING);
    }

    /** T212 still calls London Stock Exchange Group LSEl_EQ; it trades as LSEG.L, found via its ISIN. */
    @Test
    void oldTickerFallsBackToIsinAndFixesStoredHistory() {
        when(yahoo.chart("LSEG.L")).thenReturn(Optional.of(meta("LSEG.L", "GBp", "London Stock Exchange Group plc")));
        when(yahoo.search("GB00B0SWJX34")).thenReturn(List.of(
                new SearchQuote("LSEG.L", "LSE", "EQUITY", "London Stock Exchange Group plc")));
        // History synced earlier guessed the symbol from the ticker.
        orderRepository.save(new BrokerOrder(BrokerAccount.ISA, 1L, "LSEl_EQ", "LSE.L", null, null,
                BrokerOrder.Side.BUY, "MARKET", BigDecimal.ONE, new BigDecimal("9000"), "GBX",
                Instant.parse("2026-10-01T09:00:00Z"), "GBP", new BigDecimal("90"), null, null, null));
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(new Position(
                new Instrument("LSEl_EQ", "London Stock Exchange Group", "GB00B0SWJX34", "GBX"),
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("9000"), new BigDecimal("9400"),
                Instant.parse("2026-10-01T09:00:00Z"), null)));

        var result = sync.sync(false);

        assertThat(result.holdings()).isEqualTo(1);
        assertThat(item("LSEG.L").getStatus()).isEqualTo(WatchlistStatus.OWNED);
        assertThat(item("LSEG.L").getShares()).isEqualByComparingTo("2");
        assertThat(instruments.findByCompanyIdIsNull()).isEmpty();
        assertThat(orderRepository.findBySymbolOrderByFilledAtDesc("LSEG.L")).hasSize(1);
        assertThat(orderRepository.findBySymbolOrderByFilledAtDesc("LSE.L")).isEmpty();
    }

    @Test
    void unsupportedMarketsAreRecordedAsUnmapped() {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(position("SAPd_EQ", "EUR", "2", "200")));

        var result = sync.sync(false);

        assertThat(result.result()).isEqualTo(Result.SYNCED);
        assertThat(result.holdings()).isZero();
        assertThat(instruments.findByCompanyIdIsNull()).singleElement()
                .satisfies(i -> assertThat(i.getBrokerTicker()).isEqualTo("SAPd_EQ"));
        assertThat(positions.findByAccount(BrokerAccount.ISA)).hasSize(1);
    }

    @Test
    void syncedSharesAndCostCannotBeEditedButNotesCan() throws Exception {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(position("VODl_EQ", "GBX", "100", "70")));
        sync.sync(false);
        Long id = item("VOD.L").getId();

        mvc.perform(put("/api/watchlist/" + id).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"OWNED","shares":200,"costBasis":70,"costBasisCurrency":"GBX"}
                        """))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/watchlist/" + id).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"OWNED","shares":100,"costBasis":70,"costBasisCurrency":"GBX","notes":"long term"}
                        """))
                .andExpect(status().isOk());
        assertThat(item("VOD.L").getNotes()).isEqualTo("long term");
    }

    @Test
    void accountSummaryIsStoredAndShownInStatus() throws Exception {
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(position("VODl_EQ", "GBX", "100", "70")));
        when(trading212.accountSummary(BrokerAccount.ISA)).thenReturn(new AccountSummary(12345L, "GBP",
                new BigDecimal("1310.55"), new Cash(new BigDecimal("250.40"), BigDecimal.ZERO, new BigDecimal("10")),
                new Investments(new BigDecimal("1050.15"), new BigDecimal("980.00"), new BigDecimal("42.10"),
                        new BigDecimal("70.15"))));
        sync.sync(false);

        mvc.perform(get("/api/trading212/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.accounts[0].account").value("ISA"))
                .andExpect(jsonPath("$.accounts[0].positions").value(1))
                .andExpect(jsonPath("$.accounts[0].lastError").doesNotExist())
                .andExpect(jsonPath("$.accounts[0].figures.currency").value("GBP"))
                .andExpect(jsonPath("$.accounts[0].figures.totalValue").value(1310.55))
                .andExpect(jsonPath("$.accounts[0].figures.cashAvailable").value(250.40))
                .andExpect(jsonPath("$.accounts[0].figures.realisedProfitLoss").value(42.10));
    }

    private WatchlistItem item(String symbol) {
        Long companyId = companies.findBySymbol(symbol).orElseThrow().getId();
        return watchlist.findByCompanyId(companyId).orElseThrow();
    }

    private static Position position(String ticker, String currency, String quantity, String averagePrice) {
        BigDecimal qty = new BigDecimal(quantity);
        BigDecimal avg = new BigDecimal(averagePrice);
        return new Position(new Instrument(ticker, ticker, null, currency), qty, BigDecimal.ZERO, avg, avg,
                Instant.parse("2025-01-01T00:00:00Z"),
                new WalletImpact("GBP", BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    private static AccountSummary summary(String invested) {
        BigDecimal v = new BigDecimal(invested);
        return new AccountSummary(1L, "GBP", v, null, new Investments(v, v, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    private static ChartMeta meta(String symbol, String currency, String name) {
        String exchange = symbol.endsWith(".L") ? "LSE" : "NMS";
        return new ChartMeta(symbol, currency, exchange, exchange, "EQUITY", name, null,
                BigDecimal.ONE, null, null, 1797007487L);
    }
}
