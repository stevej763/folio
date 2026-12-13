package app.newstracker.marketaux;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.TestProps;

class MarketauxClientTest {

    @Test
    void requestsAllSymbolsInOneCallAndParsesEntitiesWithSentiment() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        MarketauxClient client = new MarketauxClient(builder, TestProps.create());

        // Response shape from the example in Marketaux's documentation.
        server.expect(requestTo("https://mx.test/v1/news/all?symbols=VOD.L,AAPL&filter_entities=true&language=en"
                        + "&published_after=2026-12-13T07:00&limit=3&api_token=mx-key"))
                .andRespond(withSuccess("""
                        {"meta":{"found":2,"returned":1,"limit":3,"page":1},
                         "data":[{"uuid":"70cb577e","title":"Vodafone beats forecasts","description":"Results ahead.",
                           "keywords":"","snippet":"Vodafone said...","url":"https://example.com/vod",
                           "image_url":"https://example.com/i.jpg","language":"en",
                           "published_at":"2026-12-13T07:15:00.000000Z","source":"example.com","relevance_score":null,
                           "entities":[{"symbol":"VOD.L","name":"Vodafone Group Plc","exchange":null,"country":"gb",
                             "type":"equity","industry":"Communication Services","match_score":12.1,
                             "sentiment_score":0.4215,"highlights":[]}],"similar":[]}]}
                        """, MediaType.APPLICATION_JSON));

        var articles = client.news(List.of("VOD.L", "AAPL"), Instant.parse("2026-12-13T07:00:42Z"));

        assertThat(articles).singleElement().satisfies(a -> {
            assertThat(a.title()).isEqualTo("Vodafone beats forecasts");
            assertThat(a.publishedAt()).isEqualTo(Instant.parse("2026-12-13T07:15:00Z"));
            assertThat(a.entities()).singleElement().satisfies(e -> {
                assertThat(e.symbol()).isEqualTo("VOD.L");
                assertThat(e.sentimentScore()).isEqualTo(0.4215);
            });
        });
        server.verify();
    }
}
