package app.newstracker.market;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import app.newstracker.config.AppProperties;

/** Converts between currencies using daily ECB rates from Frankfurter, refreshed every few hours. */
@Service
public class FxService {

    private static final Logger log = LoggerFactory.getLogger(FxService.class);
    private static final Duration MAX_AGE = Duration.ofHours(6);

    private final RestClient http;
    private Rates rates;
    private Instant loadedAt = Instant.EPOCH;

    public FxService(RestClient.Builder builder, AppProperties props) {
        this.http = builder.clone().baseUrl(props.providers().frankfurter().baseUrl()).build();
    }

    /** Units of each currency per 1 GBP, and the ECB date they are for. */
    public record Rates(LocalDate date, Map<String, BigDecimal> perGbp) {
    }

    /** Converts an amount in a major currency (GBP, USD, EUR, ...) to another; empty if no rate is known. */
    public Optional<BigDecimal> convert(BigDecimal amount, String from, String to) {
        if (amount == null || from == null || to == null) {
            return Optional.empty();
        }
        if (from.equals(to)) {
            return Optional.of(amount);
        }
        Optional<Rates> current = rates();
        if (current.isEmpty()) {
            return Optional.empty();
        }
        Map<String, BigDecimal> perGbp = current.get().perGbp();
        BigDecimal fromRate = perGbp.get(from);
        BigDecimal toRate = perGbp.get(to);
        if (fromRate == null || toRate == null) {
            return Optional.empty();
        }
        return Optional.of(amount.divide(fromRate, MathContext.DECIMAL64).multiply(toRate, MathContext.DECIMAL64));
    }

    public Optional<BigDecimal> toGbp(BigDecimal amount, String from) {
        return convert(amount, from, Currencies.GBP);
    }

    public synchronized Optional<Rates> rates() {
        if (Instant.now().isAfter(loadedAt.plus(MAX_AGE))) {
            try {
                Latest latest = http.get().uri("/latest?base=GBP").retrieve().body(Latest.class);
                if (latest != null && latest.rates() != null) {
                    Map<String, BigDecimal> perGbp = new HashMap<>(latest.rates());
                    perGbp.put(Currencies.GBP, BigDecimal.ONE);
                    rates = new Rates(latest.date(), Map.copyOf(perGbp));
                    loadedAt = Instant.now();
                }
            } catch (RuntimeException e) {
                // Keep using the previous rates; try again on a later call.
                log.warn("Could not refresh FX rates: {}", e.getMessage());
            }
        }
        return Optional.ofNullable(rates);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Latest(String base, LocalDate date, Map<String, BigDecimal> rates) {
    }
}
