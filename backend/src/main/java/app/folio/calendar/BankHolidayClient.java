package app.folio.calendar;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** GOV.UK's bank holidays feed: a few years back and a year or so ahead, per UK division. No key needed. */
@Component
public class BankHolidayClient {

    /** The division whose holidays close the London Stock Exchange. */
    static final String DIVISION = "england-and-wales";

    private final RestClient http;
    private final String url;

    public BankHolidayClient(RestClient.Builder builder,
                             @Value("${app.holidays.url:https://www.gov.uk/bank-holidays.json}") String url) {
        this.http = builder.clone().build();
        this.url = url;
    }

    /** England and Wales bank holidays, as GOV.UK lists them. */
    public List<Holiday> englandAndWales() {
        Map<String, Division> body = http.get().uri(url).retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<Map<String, Division>>() {
                });
        Division division = body == null ? null : body.get(DIVISION);
        if (division == null || division.events() == null) {
            throw new IllegalStateException("GOV.UK's bank holidays have no " + DIVISION + " list");
        }
        return division.events();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Division(String division, List<Holiday> events) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Holiday(LocalDate date, String title) {
    }
}
