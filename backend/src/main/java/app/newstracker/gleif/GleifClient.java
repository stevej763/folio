package app.newstracker.gleif;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import app.newstracker.config.AppProperties;

/** GLEIF LEI register (free, no key). */
@Component
public class GleifClient {

    private final RestClient http;

    public GleifClient(RestClient.Builder builder, AppProperties props) {
        this.http = builder.clone().baseUrl(props.providers().gleif().baseUrl()).build();
    }

    /** LEI records whose legal name matches exactly (case-insensitive) in the given country. */
    public List<LeiRecord> findByLegalName(String legalName, String country) {
        Response response = http.get()
                .uri(b -> b.path("/lei-records")
                        .queryParam("filter[entity.legalName]", "{name}")
                        .queryParam("filter[entity.legalAddress.country]", "{country}")
                        .queryParam("page[size]", 10)
                        .build(legalName, country))
                .retrieve()
                .body(Response.class);
        if (response == null || response.data() == null) {
            return List.of();
        }
        return response.data().stream()
                .map(d -> new LeiRecord(d.attributes().lei(),
                        d.attributes().entity().legalName().name(),
                        d.attributes().entity().registeredAs(),
                        d.attributes().entity().status(),
                        d.attributes().registration().status()))
                .toList();
    }

    public record LeiRecord(String lei, String legalName, String registeredAs, String entityStatus,
                            String registrationStatus) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Data> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(Attributes attributes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Attributes(String lei, Entity entity, Registration registration) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Entity(Name legalName, String registeredAs, String status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Name(String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Registration(String status) {
    }
}
