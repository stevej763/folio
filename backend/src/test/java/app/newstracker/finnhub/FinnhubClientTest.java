package app.newstracker.finnhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.config.AppProperties;

class FinnhubClientTest {

    private MockRestServiceServer server;
    private FinnhubClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        var props = new AppProperties(
                new AppProperties.Providers(
                        new AppProperties.Finnhub("secret", "https://finnhub.test/api/v1", 6000),
                        new AppProperties.Sec("ua", "https://data.sec.test", "https://www.sec.test", 10)),
                new AppProperties.Ingest(false, 7));
        client = new FinnhubClient(builder, props);
    }

    @Test
    void sendsKeyAsHeaderAndParsesNews() {
        server.expect(requestTo("https://finnhub.test/api/v1/company-news?symbol=AAPL&from=2026-12-10&to=2026-12-13"))
                .andExpect(header("X-Finnhub-Token", "secret"))
                .andRespond(withSuccess("""
                        [{"category":"company","datetime":1797157501,"headline":"Apple ships thing",
                          "id":1,"image":"","related":"AAPL","source":"Yahoo","summary":"s","url":"https://x/1",
                          "unexpected":"ignored"}]
                        """, MediaType.APPLICATION_JSON));

        var news = client.companyNews("AAPL", LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 13));

        assertThat(news).singleElement().satisfies(n -> {
            assertThat(n.headline()).isEqualTo("Apple ships thing");
            assertThat(n.publishedAt().getEpochSecond()).isEqualTo(1797157501L);
        });
        server.verify();
    }

    @Test
    void unknownSymbolGivesEmptyProfileAndQuote() {
        server.expect(requestTo("https://finnhub.test/api/v1/stock/profile2?symbol=ZZZZ"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://finnhub.test/api/v1/quote?symbol=ZZZZ"))
                .andRespond(withSuccess("""
                        {"c":0,"d":null,"dp":null,"h":0,"l":0,"o":0,"pc":0,"t":0}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.profile("ZZZZ")).isEmpty();
        assertThat(client.quote("ZZZZ")).isEmpty();
    }
}
