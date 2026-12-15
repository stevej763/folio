package app.folio.trading212;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpClientErrorException;

import app.folio.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import app.folio.ingest.ProviderCursorRepository;
import app.folio.trading212.Trading212Models.Dividend;
import app.folio.trading212.Trading212Models.Fill;
import app.folio.trading212.Trading212Models.FillWalletImpact;
import app.folio.trading212.Trading212Models.HistoricalOrder;
import app.folio.trading212.Trading212Models.Instrument;
import app.folio.trading212.Trading212Models.Order;
import app.folio.trading212.Trading212Models.Page;

@WithMockUser
class HistorySyncTest extends IntegrationTest {

    @Autowired
    HistorySyncService history;

    @Autowired
    BrokerOrderRepository orders;

    @Autowired
    BrokerDividendRepository dividends;

    @Autowired
    ProviderCursorRepository cursors;

    @Autowired
    MockMvc mvc;

    @Autowired
    MeterRegistry registry;

    @BeforeEach
    void configure() {
        when(trading212.isConfigured()).thenReturn(true);
        when(trading212.accounts()).thenReturn(List.of(BrokerAccount.ISA));
        when(trading212.dividends(eq(BrokerAccount.ISA), any())).thenReturn(new Page<>(List.of(), null));
    }

    @AfterEach
    void cleanUp() {
        orders.deleteAll();
        dividends.deleteAll();
        cursors.deleteAll();
    }

    @Test
    void backfillsEveryPageKeepingOnlyFilledOrdersThenStopsAtKnownOnes() {
        when(trading212.orders(BrokerAccount.ISA, null)).thenReturn(new Page<>(List.of(
                order(3, "VODl_EQ", "SELL", "40", "75.5", "2026-11-20T10:00:00Z"),
                cancelled(2, "VODl_EQ")), "/api/v0/equity/history/orders?limit=50&cursor=2"));
        when(trading212.orders(BrokerAccount.ISA, "/api/v0/equity/history/orders?limit=50&cursor=2"))
                .thenReturn(new Page<>(List.of(order(1, "VODl_EQ", "BUY", "100", "70.1", "2026-10-01T09:00:00Z")), null));

        var first = history.sync();

        assertThat(first.orders()).isEqualTo(2);
        assertThat(orders.findBySymbolOrderByFilledAtDesc("VOD.L"))
                .extracting(BrokerOrder::getSide, BrokerOrder::getQuantity)
                .usingRecursiveFieldByFieldElementComparator()
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(BrokerOrder.Side.SELL, new BigDecimal("40.0000000000")),
                        org.assertj.core.groups.Tuple.tuple(BrokerOrder.Side.BUY, new BigDecimal("100.0000000000")));

        // Next run: nothing new on the first page, so the older page isn't fetched again.
        clearInvocations(trading212);
        var second = history.sync();

        assertThat(second.orders()).isZero();
        verify(trading212, times(1)).orders(eq(BrokerAccount.ISA), isNull());
        verify(trading212, never()).orders(BrokerAccount.ISA, "/api/v0/equity/history/orders?limit=50&cursor=2");
    }

    @Test
    void negativeQuantityWithoutSideIsASell() {
        when(trading212.orders(BrokerAccount.ISA, null)).thenReturn(new Page<>(List.of(
                order(7, "AAPL_US_EQ", null, "-2", "190", "2026-11-01T15:00:00Z")), null));

        history.sync();

        assertThat(orders.findBySymbolOrderByFilledAtDesc("AAPL")).singleElement().satisfies(o -> {
            assertThat(o.getSide()).isEqualTo(BrokerOrder.Side.SELL);
            assertThat(o.getQuantity()).isEqualByComparingTo("2");
        });
    }

    @Test
    void dividendsAreStoredAndSummarisedByYearAndCompany() throws Exception {
        when(trading212.orders(eq(BrokerAccount.ISA), any())).thenReturn(new Page<>(List.of(), null));
        when(trading212.dividends(BrokerAccount.ISA, null)).thenReturn(new Page<>(List.of(
                dividend("d3", "VODl_EQ", "12.40", "2026-08-01T00:00:00Z"),
                dividend("d2", "VODl_EQ", "11.90", "2026-02-01T00:00:00Z"),
                dividend("d1", "AAPL_US_EQ", "1.10", "2025-11-14T00:00:00Z")), null));

        history.sync();

        mvc.perform(get("/api/trading212/dividends").param("symbol", "vod.l"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].amount").value(12.40));
        mvc.perform(get("/api/trading212/dividends/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].currency").value("GBP"))
                .andExpect(jsonPath("$[0].total").value(25.40))
                .andExpect(jsonPath("$[0].byYear[0].year").value(2026))
                .andExpect(jsonPath("$[0].byYear[0].amount").value(24.30))
                .andExpect(jsonPath("$[0].byYear[1].year").value(2025))
                .andExpect(jsonPath("$[0].byCompany[0].symbol").value("VOD.L"))
                .andExpect(jsonPath("$[0].byCompany[0].payments").value(2));
    }

    @Test
    void missingScopeIsRecordedWithoutStoppingDividends() throws Exception {
        when(trading212.orders(eq(BrokerAccount.ISA), any())).thenThrow(HttpClientErrorException.create(
                HttpStatus.FORBIDDEN, "Forbidden", null, "Scope( history:orders ) missing for API key".getBytes(), null));
        when(trading212.dividends(BrokerAccount.ISA, null)).thenReturn(new Page<>(List.of(
                dividend("d1", "VODl_EQ", "5.00", "2026-08-01T00:00:00Z")), null));
        double ordersFailed = syncs("orders", "failed");
        double dividendsSynced = syncs("dividends", "success");

        var result = history.sync();

        assertThat(syncs("orders", "failed") - ordersFailed).isEqualTo(1);
        assertThat(syncs("dividends", "success") - dividendsSynced).isEqualTo(1);

        assertThat(result.dividends()).isEqualTo(1);
        assertThat(result.errors()).singleElement().asString().contains("history:orders");
        assertThat(history.status(BrokerAccount.ISA, HistorySyncService.Kind.ORDERS).lastError()).contains("403");
        assertThat(history.status(BrokerAccount.ISA, HistorySyncService.Kind.DIVIDENDS).count()).isEqualTo(1);
    }

    private double syncs(String type, String outcome) {
        return registry.get("folio.trading212.sync").tags("type", type, "outcome", outcome).counter().count();
    }

    private static HistoricalOrder order(long id, String ticker, String side, String quantity, String price,
                                         String filledAt) {
        Instant at = Instant.parse(filledAt);
        BigDecimal qty = new BigDecimal(quantity);
        return new HistoricalOrder(
                new Order(id, ticker, new Instrument(ticker, ticker, null, ticker.endsWith("l_EQ") ? "GBX" : "USD"),
                        "MARKET", side, "FILLED", qty, qty, null, "GBP", at),
                new Fill(id * 10, at, new BigDecimal(price), qty, "TRADE",
                        new FillWalletImpact("GBP", BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO,
                                List.of(Map.of("name", "STAMP_DUTY", "quantity", 0.35)))));
    }

    private static HistoricalOrder cancelled(long id, String ticker) {
        return new HistoricalOrder(new Order(id, ticker, null, "LIMIT", "BUY", "CANCELLED", BigDecimal.TEN,
                BigDecimal.ZERO, null, "GBP", Instant.parse("2026-11-01T09:00:00Z")), null);
    }

    private static Dividend dividend(String reference, String ticker, String amount, String paidOn) {
        return new Dividend(ticker, ticker.endsWith("l_EQ") ? "GBX" : "USD", null, new BigDecimal(amount), "GBP",
                new BigDecimal("2.25"), new BigDecimal("500"), Instant.parse(paidOn), reference, "ORDINARY");
    }
}
