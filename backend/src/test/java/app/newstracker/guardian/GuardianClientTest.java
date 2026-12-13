package app.newstracker.guardian;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.time.LocalDate;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.TestProps;

class GuardianClientTest {

    @Test
    void searchesNewestFirstFromADateAndParsesResults() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GuardianClient client = new GuardianClient(builder, TestProps.create());

        server.expect(requestTo(Matchers.startsWith("https://guardian.test/search?")))
                .andExpect(queryParam("q", "%22Vodafone%20Group%22%20OR%20%22Lloyds%20Banking%20Group%22"))
                .andExpect(queryParam("from-date", "2026-12-13"))
                .andExpect(queryParam("order-by", "newest"))
                .andExpect(queryParam("show-fields", "trailText"))
                .andExpect(queryParam("api-key", "g-key"))
                .andRespond(withSuccess("""
                        {"response":{"status":"ok","userTier":"developer","total":1,"startIndex":1,"pageSize":50,
                          "currentPage":1,"pages":1,"orderBy":"newest","results":[{"id":"business/2026/dec/13/vodafone",
                          "type":"article","sectionId":"business","sectionName":"Business",
                          "webPublicationDate":"2026-12-13T09:30:00Z","webTitle":"Vodafone to cut 1,000 UK jobs",
                          "webUrl":"https://www.theguardian.com/business/2026/dec/13/vodafone",
                          "apiUrl":"https://content.guardianapis.com/business/2026/dec/13/vodafone",
                          "fields":{"trailText":"Telecoms group <strong>restructures</strong> UK arm"},
                          "isHosted":false}]}}
                        """, MediaType.APPLICATION_JSON));

        var results = client.search("\"Vodafone Group\" OR \"Lloyds Banking Group\"", LocalDate.of(2026, 12, 13));

        assertThat(results).singleElement().satisfies(r -> {
            assertThat(r.webTitle()).isEqualTo("Vodafone to cut 1,000 UK jobs");
            assertThat(r.webPublicationDate()).isEqualTo(Instant.parse("2026-12-13T09:30:00Z"));
            assertThat(r.trailText()).contains("restructures");
        });
        server.verify();
    }
}
