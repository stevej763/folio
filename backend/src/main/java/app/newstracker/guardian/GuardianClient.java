package app.newstracker.guardian;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;

/** Guardian Open Platform content search (developer key: 1 call/second, 500/day). */
@Component
public class GuardianClient {

    private final RestClient http;
    private final AppProperties.Guardian cfg;
    private final RateLimiter limiter = new RateLimiter(1, Duration.ofSeconds(1));

    public GuardianClient(RestClient.Builder builder, AppProperties props) {
        this.cfg = props.providers().guardian();
        this.http = builder.clone().baseUrl(cfg.baseUrl()).build();
    }

    public boolean isConfigured() {
        return cfg.configured();
    }

    /** Newest content matching the query, published on or after the given date (day granularity). */
    public List<Result> search(String query, LocalDate fromDate) {
        if (!isConfigured()) {
            throw new IllegalStateException("GUARDIAN_API_KEY is not configured");
        }
        limiter.acquire();
        Response response = http.get()
                .uri(b -> b.path("/search")
                        .queryParam("q", "{q}")
                        .queryParam("from-date", fromDate.toString())
                        .queryParam("order-by", "newest")
                        .queryParam("page-size", 50)
                        .queryParam("show-fields", "trailText")
                        .queryParam("api-key", "{key}")
                        .build(query, cfg.apiKey().strip()))
                .retrieve()
                .body(Response.class);
        return response == null || response.response() == null || response.response().results() == null
                ? List.of()
                : response.response().results();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(Body response) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Body(String status, List<Result> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(String id, String sectionName, Instant webPublicationDate, String webTitle, String webUrl,
                         Map<String, String> fields) {

        public String trailText() {
            return fields == null ? null : fields.get("trailText");
        }
    }
}
