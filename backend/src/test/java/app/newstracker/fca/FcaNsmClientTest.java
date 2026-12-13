package app.newstracker.fca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.TestProps;

class FcaNsmClientTest {

    @Test
    void searchesByLeiAndParsesAnnouncements() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FcaNsmClient client = new FcaNsmClient(builder, TestProps.create());

        // Shape recorded from api.data.fca.org.uk on 2026-12-13.
        server.expect(requestTo("https://fca.test/search?index=nsm-search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"from":0,"size":2,"sort":"publication_date","sortorder":"desc",
                         "criteriaObj":{"criteria":[{"name":"lei","value":"213800TB53ELEUKM7Q61"}]}}
                        """))
                .andRespond(withSuccess("""
                        {"hits":{"total":{"value":1095,"relation":"eq"},"hits":[{"_source":{
                          "submitted_date":"2026-12-11T12:30:10Z","source":"RNS","type":"Holding(s) in Company",
                          "category_group":"Holdings","lei":"213800TB53ELEUKM7Q61",
                          "company":"VODAFONE GROUP PUBLIC LIMITED COMPANY","headline":"Holding(s) in Company",
                          "download_link":"NSM/RNS/563bf24a.html","disclosure_id":"563bf24a",
                          "publication_date":"2026-12-11T12:19:44Z","related_org":[]}}]}}
                        """, MediaType.APPLICATION_JSON));

        var page = client.byLei("213800TB53ELEUKM7Q61", 0, 2);

        assertThat(page).singleElement().satisfies(a -> {
            assertThat(a.disclosureId()).isEqualTo("563bf24a");
            assertThat(a.type()).isEqualTo("Holding(s) in Company");
            assertThat(a.categoryGroup()).isEqualTo("Holdings");
            assertThat(a.publicationDate()).isEqualTo(Instant.parse("2026-12-11T12:19:44Z"));
        });
        server.verify();
    }
}
