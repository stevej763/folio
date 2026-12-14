package app.folio.trading212;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.folio.TestProps;
import app.folio.common.RateLimiter;

class Trading212ClientTest {

    private MockRestServiceServer server;
    private Trading212Client client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new Trading212Client(builder, TestProps.create(), (permits, period) -> new RateLimiter(permits, Duration.ZERO));
    }

    @Test
    void onlyAccountsWithKeysAreConfigured() {
        assertThat(client.accounts()).containsExactly(BrokerAccount.ISA);
    }

    /** A real ISA response (Dec 2026): GBX means pence, and createdAt carries an offset rather than Z. */
    @Test
    void parsesRealLondonPositionInPence() {
        server.expect(requestTo("https://t212.test/api/v0/equity/positions"))
                .andRespond(withSuccess("""
                        [{"instrument":{"ticker":"RPIl_EQ","name":"Raspberry PI","isin":"GB00BS3DYQ52","currency":"GBX"},
                          "createdAt":"2026-11-18T13:15:20.000+02:00",
                          "quantity":52.9053254400,"quantityAvailableForTrading":52.9053254400,"quantityInPies":0,
                          "currentPrice":488.0,"averagePricePaid":423.53014207,
                          "walletImpact":{"currency":"GBP","totalCost":224.070000,"currentValue":258.18,
                                          "unrealizedProfitLoss":34.11,"fxImpact":null}}]
                        """, MediaType.APPLICATION_JSON));

        var p = client.positions(BrokerAccount.ISA).getFirst();

        assertThat(Trading212Symbols.toSymbol(p.instrument().ticker())).hasValueSatisfying(s ->
                assertThat(s.symbol()).isEqualTo("RPI.L"));
        assertThat(p.createdAt()).isEqualTo(java.time.Instant.parse("2026-11-18T11:15:20Z"));
        assertThat(p.walletImpact().fxImpact()).isNull();
        // Pence: quantity x average price paid, in pounds, is T212's own total cost.
        assertThat(p.quantity().multiply(p.averagePricePaid()).movePointLeft(2))
                .isCloseTo(p.walletImpact().totalCost(), org.assertj.core.data.Offset.offset(new BigDecimal("0.01")));
    }

    @Test
    void sendsBasicAuthAndParsesPositions() {
        String expected = "Basic " + Base64.getEncoder()
                .encodeToString("isa-key:isa-secret".getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo("https://t212.test/api/v0/equity/positions"))
                .andExpect(header("Authorization", expected))
                .andRespond(withSuccess("""
                        [{"instrument":{"ticker":"VODl_EQ","name":"Vodafone","isin":"GB00BH4HKS39","currency":"GBX"},
                          "quantity":120.5,"quantityAvailableForTrading":120.5,"quantityInPies":0,
                          "averagePricePaid":71.2,"currentPrice":73.1,"createdAt":"2025-03-01T09:12:00Z",
                          "walletImpact":{"currency":"GBP","currentValue":88.09,"totalCost":85.80,
                                          "unrealizedProfitLoss":2.29,"fxImpact":0},
                          "somethingNew":true}]
                        """, MediaType.APPLICATION_JSON));

        var positions = client.positions(BrokerAccount.ISA);

        assertThat(positions).singleElement().satisfies(p -> {
            assertThat(p.instrument().ticker()).isEqualTo("VODl_EQ");
            assertThat(p.instrument().currency()).isEqualTo("GBX");
            assertThat(p.quantity()).isEqualByComparingTo("120.5");
            assertThat(p.averagePricePaid()).isEqualByComparingTo("71.2");
            assertThat(p.walletImpact().totalCost()).isEqualByComparingTo(new BigDecimal("85.80"));
        });
        server.verify();
    }

    @Test
    void pagesThroughOrderHistoryUsingNextPagePath() {
        server.expect(requestTo("https://t212.test/api/v0/equity/history/orders?limit=50"))
                .andRespond(withSuccess("""
                        {"items":[{"order":{"id":101,"ticker":"VODl_EQ","side":"BUY","type":"MARKET","status":"FILLED",
                                            "instrument":{"ticker":"VODl_EQ","name":"Vodafone","isin":"GB00BH4HKS39","currency":"GBX"},
                                            "filledQuantity":100,"currency":"GBP","createdAt":"2026-11-02T09:00:00Z"},
                                   "fill":{"id":9001,"filledAt":"2026-11-02T09:00:01.000+00:00","price":71.2,"quantity":100,
                                           "walletImpact":{"currency":"GBP","fxRate":1,"netValue":71.55,"realisedProfitLoss":0,
                                                           "taxes":[{"name":"STAMP_DUTY","quantity":0.35,"currency":"GBP"}]}}}],
                         "nextPagePath":"/api/v0/equity/history/orders?limit=50&cursor=1730538001000"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://t212.test/api/v0/equity/history/orders?limit=50&cursor=1730538001000"))
                .andRespond(withSuccess("""
                        {"items":[],"nextPagePath":null}
                        """, MediaType.APPLICATION_JSON));

        var first = client.orders(BrokerAccount.ISA, null);
        var second = client.orders(BrokerAccount.ISA, first.nextPagePath());

        assertThat(first.items()).singleElement().satisfies(h -> {
            assertThat(h.order().id()).isEqualTo(101L);
            assertThat(h.fill().price()).isEqualByComparingTo("71.2");
            assertThat(HistorySyncService.fees(h.fill().walletImpact().taxes())).isEqualByComparingTo("0.35");
        });
        assertThat(second.items()).isEmpty();
        assertThat(second.nextPagePath()).isNull();
        server.verify();
    }

    @Test
    void pagesThroughCashTransactions() {
        server.expect(requestTo("https://t212.test/api/v0/history/transactions?limit=50"))
                .andRespond(withSuccess("""
                        {"items":[{"type":"DEPOSIT","amount":500,"reference":"abc","dateTime":"2026-11-02T09:00:00Z"}],
                         "nextPagePath":"/api/v0/history/transactions?limit=50&cursor=abc"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://t212.test/api/v0/history/transactions?limit=50&cursor=abc"))
                .andRespond(withSuccess("""
                        {"items":[],"nextPagePath":null}
                        """, MediaType.APPLICATION_JSON));

        var first = client.transactions(BrokerAccount.ISA, null);
        var second = client.transactions(BrokerAccount.ISA, first.nextPagePath());

        assertThat(first.items()).singleElement().satisfies(t -> {
            assertThat(t.type()).isEqualTo("DEPOSIT");
            assertThat(t.amount()).isEqualByComparingTo("500");
        });
        assertThat(second.items()).isEmpty();
        server.verify();
    }

    @Test
    void feesToleratesOddShapes() {
        assertThat(HistorySyncService.fees(null)).isNull();
        assertThat(HistorySyncService.fees("nope")).isNull();
        assertThat(HistorySyncService.fees(java.util.List.of(java.util.Map.of("quantity", -0.5), java.util.Map.of("x", 1))))
                .isEqualByComparingTo("0.5");
    }
}
