package app.newstracker.companieshouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.newstracker.TestProps;
import app.newstracker.companieshouse.CompaniesHouseClient.FilingItem;

class CompaniesHouseClientTest {

    @Test
    void sendsKeyAsBasicAuthAndParsesFilingHistory() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CompaniesHouseClient client = new CompaniesHouseClient(builder, TestProps.create());

        server.expect(requestTo("https://ch.test/company/01833679/filing-history?items_per_page=5"))
                // base64("ch-key:")
                .andExpect(header("Authorization", "Basic Y2gta2V5Og=="))
                .andRespond(withSuccess("""
                        {"items":[{"transaction_id":"MzQ1","category":"officers","type":"TM01",
                          "description":"termination-director-company-with-name-termination-date",
                          "description_values":{"officer_name":"Jane Smith","termination_date":"2026-12-01"},
                          "date":"2026-12-03","links":{"self":"/company/01833679/filing-history/MzQ1",
                          "document_metadata":"https://document-api/x"}}],"total_count":1}
                        """, MediaType.APPLICATION_JSON));

        var items = client.filingHistory("01833679", 5);

        assertThat(items).singleElement().satisfies(i -> {
            assertThat(i.type()).isEqualTo("TM01");
            assertThat(i.date()).isEqualTo(LocalDate.of(2026, 12, 3));
            assertThat(ChFilingTitles.title(i)).isEqualTo("Director resigned: Jane Smith");
            assertThat(ChFilingTitles.isNoisy(i)).isFalse();
        });
    }

    @Test
    void titlesAndNoise() {
        var accounts = new FilingItem("1", "accounts", "AA", "accounts-with-accounts-type-group",
                Map.of("made_up_date", "2026-03-31"), LocalDate.now(), Map.of());
        var confirmation = new FilingItem("2", "confirmation-statement", "CS01",
                "confirmation-statement-with-no-updates", Map.of(), LocalDate.now(), Map.of());
        var other = new FilingItem("3", "resolution", "RESOLUTIONS", "resolution-with-date", Map.of(), LocalDate.now(), Map.of());

        assertThat(ChFilingTitles.title(accounts)).isEqualTo("Accounts filed (made up to 2026-03-31)");
        assertThat(ChFilingTitles.isNoisy(confirmation)).isTrue();
        assertThat(ChFilingTitles.title(other)).isEqualTo("Resolution");
    }
}
