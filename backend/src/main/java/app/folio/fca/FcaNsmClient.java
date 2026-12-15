package app.folio.fca;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import app.folio.common.RateLimiter;
import app.folio.config.AppProperties;

/**
 * The FCA National Storage Mechanism search API used by data.fca.org.uk. It is public and needs no key,
 * but is not formally documented, so the request mirrors what the FCA's own site sends.
 */
@Component
public class FcaNsmClient {

    private final RestClient http;
    private final String searchUrl;
    private final RateLimiter limiter = new RateLimiter(2, Duration.ofSeconds(1));

    public FcaNsmClient(RestClient.Builder builder, AppProperties props) {
        this.searchUrl = props.providers().fca().searchUrl();
        this.http = builder.clone().defaultHeader("User-Agent", "Mozilla/5.0 (compatible; Folio/0.1)").build();
    }

    /** One page of announcements by the issuer with this LEI, newest first. */
    public List<Announcement> byLei(String lei, int from, int size) {
        Map<String, Object> body = Map.of(
                "from", from,
                "size", size,
                "sort", "publication_date",
                "sortorder", "desc",
                "criteriaObj", Map.of("criteria", List.of(Map.of("name", "lei", "value", lei))));
        limiter.acquire();
        Response response = http.post().uri(java.net.URI.create(searchUrl))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Response.class);
        if (response == null || response.hits() == null || response.hits().hits() == null) {
            return List.of();
        }
        return response.hits().hits().stream().map(Hit::source).toList();
    }

    /** The announcement's document as served (HTML or PDF), from its full artefact URL. */
    public byte[] artefact(String url) {
        limiter.acquire();
        byte[] body = http.get().uri(java.net.URI.create(url)).retrieve().body(byte[].class);
        return body == null ? new byte[0] : body;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(Hits hits) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Hits(List<Hit> hits) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Hit(@com.fasterxml.jackson.annotation.JsonProperty("_source") Announcement source) {
    }

    /** One NSM disclosure. {@code type} is the RNS headline category, e.g. "Trading Statement". */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Announcement(@com.fasterxml.jackson.annotation.JsonProperty("disclosure_id") String disclosureId,
                               String lei,
                               String company,
                               String headline,
                               String type,
                               @com.fasterxml.jackson.annotation.JsonProperty("category_group") String categoryGroup,
                               String source,
                               @com.fasterxml.jackson.annotation.JsonProperty("publication_date") Instant publicationDate,
                               @com.fasterxml.jackson.annotation.JsonProperty("download_link") String downloadLink) {
    }
}
