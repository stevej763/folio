package app.newstracker.marketaux;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;

/**
 * Marketaux news API (https://www.marketaux.com/documentation). The token is a query parameter by
 * design of the API; it is never logged by this client.
 */
@Component
public class MarketauxClient {

    private static final DateTimeFormatter PUBLISHED_AFTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm").withZone(ZoneOffset.UTC);

    private final RestClient http;
    private final AppProperties.Marketaux cfg;
    private final RateLimiter limiter = new RateLimiter(1, Duration.ofSeconds(1));

    public MarketauxClient(RestClient.Builder builder, AppProperties props) {
        this.cfg = props.providers().marketaux();
        this.http = builder.clone().baseUrl(cfg.baseUrl()).build();
    }

    public boolean isConfigured() {
        return cfg.configured();
    }

    /** Latest English articles mentioning any of the symbols, with only those symbols' entities returned. */
    public List<Article> news(Collection<String> symbols, Instant publishedAfter) {
        if (!isConfigured()) {
            throw new IllegalStateException("MARKETAUX_API_KEY is not configured");
        }
        limiter.acquire();
        Response response = http.get()
                // Symbols ([A-Z0-9.-]) and the timestamp go in literally, as the API documents them.
                .uri(b -> b.path("/news/all")
                        .queryParam("symbols", String.join(",", symbols))
                        .queryParam("filter_entities", true)
                        .queryParam("language", "en")
                        .queryParam("published_after", PUBLISHED_AFTER.format(publishedAfter))
                        .queryParam("limit", cfg.articlesPerRequest())
                        .queryParam("api_token", "{token}")
                        .build(cfg.apiKey().strip()))
                .retrieve()
                .body(Response.class);
        return response == null || response.data() == null ? List.of() : response.data();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Article> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Article(String uuid, String title, String description, String snippet, String url,
                          @JsonProperty("image_url") String imageUrl,
                          @JsonProperty("published_at") Instant publishedAt,
                          String source,
                          List<Entity> entities) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entity(String symbol, String name, String exchange, String country, String type,
                         @JsonProperty("match_score") Double matchScore,
                         @JsonProperty("sentiment_score") Double sentimentScore) {
    }
}
