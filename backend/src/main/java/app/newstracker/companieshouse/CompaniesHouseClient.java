package app.newstracker.companieshouse;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;

/** Companies House public data API. The API key is the HTTP basic-auth username, with no password. */
@Component
public class CompaniesHouseClient {

    private final RestClient http;
    private final boolean configured;
    /** The API allows 600 requests per 5 minutes. */
    private final RateLimiter limiter = new RateLimiter(2, Duration.ofSeconds(1));

    public CompaniesHouseClient(RestClient.Builder builder, AppProperties props) {
        var cfg = props.providers().companiesHouse();
        this.configured = cfg.configured();
        String auth = configured
                ? "Basic " + Base64.getEncoder().encodeToString((cfg.apiKey().strip() + ":").getBytes(StandardCharsets.UTF_8))
                : "";
        this.http = builder.clone().baseUrl(cfg.baseUrl()).defaultHeader(HttpHeaders.AUTHORIZATION, auth).build();
    }

    public boolean isConfigured() {
        return configured;
    }

    /** Most recent filings first. */
    public List<FilingItem> filingHistory(String companyNumber, int count) {
        if (!configured) {
            throw new IllegalStateException("COMPANIES_HOUSE_API_KEY is not configured");
        }
        limiter.acquire();
        FilingHistory history = http.get()
                .uri("/company/{number}/filing-history?items_per_page={count}", companyNumber, count)
                .retrieve()
                .body(FilingHistory.class);
        return history == null || history.items() == null ? List.of() : history.items();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FilingHistory(List<FilingItem> items) {
    }

    /**
     * One filing. {@code description} is a key such as "appoint-person-director-company-with-name-date";
     * {@code descriptionValues} fills in names and dates.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FilingItem(@JsonProperty("transaction_id") String transactionId,
                             String category,
                             String type,
                             String description,
                             @JsonProperty("description_values") Map<String, Object> descriptionValues,
                             LocalDate date,
                             Map<String, String> links) {
    }
}
