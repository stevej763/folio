package app.newstracker.yahoo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.TestProps;
import app.newstracker.market.Currencies;

class YahooClientTest {

    private MockRestServiceServer server;
    private YahooClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new YahooClient(builder, TestProps.create());
    }

    @Test
    void parsesLondonChartMetaInPence() {
        server.expect(requestTo("https://yahoo.test/v8/finance/chart/VOD.L?range=1d&interval=1d"))
                .andExpect(header("User-Agent", "test-agent"))
                .andRespond(withSuccess("""
                        {"chart":{"result":[{"meta":{"currency":"GBp","symbol":"VOD.L","exchangeName":"LSE",
                          "fullExchangeName":"LSE","instrumentType":"EQUITY",
                          "longName":"Vodafone Group Public Limited Company","shortName":"VODAFONE GROUP PLC ORD USD0.20 ",
                          "regularMarketPrice":115.5,"chartPreviousClose":111.4,"regularMarketTime":1797007487}}],
                          "error":null}}
                        """, MediaType.APPLICATION_JSON));

        var meta = client.chart("VOD.L").orElseThrow();

        assertThat(meta.displayName()).isEqualTo("Vodafone Group Public Limited Company");
        assertThat(Currencies.normalize(meta.currency())).isEqualTo("GBX");
        assertThat(meta.regularMarketPrice()).isEqualByComparingTo("115.5");
    }

    @Test
    void unknownSymbolIsEmpty() {
        server.expect(requestTo("https://yahoo.test/v8/finance/chart/NOPE.L?range=1d&interval=1d"))
                .andRespond(withResourceNotFound().contentType(MediaType.APPLICATION_JSON).body("""
                        {"chart":{"result":null,"error":{"code":"Not Found","description":"No data found"}}}
                        """));
        assertThat(client.chart("NOPE.L")).isEmpty();
    }

    @Test
    void searchFindsListingsByIsin() {
        server.expect(requestTo("https://yahoo.test/v1/finance/search?q=GB00B0SWJX34&quotesCount=10&newsCount=0"))
                .andRespond(withSuccess("""
                        {"explains":[],"count":1,"quotes":[{"exchange":"LSE","shortname":"LONDON STOCK EXCHANGE GROUP PL",
                          "quoteType":"EQUITY","symbol":"LSEG.L","index":"quotes","score":20003.0,"typeDisp":"Equity",
                          "longname":"London Stock Exchange Group plc","isYahooFinance":true}],"news":[]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.search("GB00B0SWJX34")).singleElement().satisfies(q -> {
            assertThat(q.symbol()).isEqualTo("LSEG.L");
            assertThat(q.quoteType()).isEqualTo("EQUITY");
        });
    }
}
