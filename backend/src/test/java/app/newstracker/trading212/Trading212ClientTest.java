package app.newstracker.trading212;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.TestProps;

class Trading212ClientTest {

    private MockRestServiceServer server;
    private Trading212Client client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new Trading212Client(builder, TestProps.create());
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
}
