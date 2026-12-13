package app.newstracker.yahoo;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;

/**
 * Yahoo Finance's unofficial chart endpoint. It is free and covers London (prices in pence, "GBp"),
 * US listings, indices and FX, but may change without notice, so callers treat it as best-effort.
 */
@Component
public class YahooClient {

    private final RestClient http;
    private final RateLimiter limiter;

    public YahooClient(RestClient.Builder builder, AppProperties props) {
        var cfg = props.providers().yahoo();
        this.limiter = new RateLimiter(Math.max(1, cfg.requestsPerSecond()), Duration.ofSeconds(1));
        this.http = builder.clone()
                .baseUrl(cfg.chartBaseUrl())
                .defaultHeader("User-Agent", cfg.userAgent())
                .build();
    }

    /** Latest price and instrument details; empty if Yahoo does not know the symbol. */
    public Optional<ChartMeta> chart(String yahooSymbol) {
        limiter.acquire();
        try {
            ChartResponse response = http.get()
                    .uri("/v8/finance/chart/{symbol}?range=1d&interval=1d", yahooSymbol)
                    .retrieve()
                    .body(ChartResponse.class);
            return Optional.ofNullable(response)
                    .map(ChartResponse::chart)
                    .map(Chart::result)
                    .filter(results -> !results.isEmpty())
                    .map(results -> results.getFirst().meta());
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    /**
     * Yahoo symbols matching a free-text query, best match first. Also finds listings by ISIN, which
     * helps when a broker uses an old ticker (Trading 212's LSE for LSEG.L).
     */
    public List<SearchQuote> search(String query) {
        limiter.acquire();
        SearchResponse response = http.get()
                .uri("/v1/finance/search?q={q}&quotesCount=10&newsCount=0", query)
                .retrieve()
                .body(SearchResponse.class);
        return response == null || response.quotes() == null ? List.of() : response.quotes();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SearchResponse(List<SearchQuote> quotes) {
    }

    /** {@code quoteType} is EQUITY, ETF, ... */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SearchQuote(String symbol, String exchange, String quoteType, String longname) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChartResponse(Chart chart) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Chart(List<ChartResult> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChartResult(ChartMeta meta) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChartMeta(String symbol,
                            String currency,
                            String exchangeName,
                            String fullExchangeName,
                            String instrumentType,
                            String longName,
                            String shortName,
                            BigDecimal regularMarketPrice,
                            BigDecimal chartPreviousClose,
                            BigDecimal regularMarketChangePercent,
                            Long regularMarketTime) {

        public String displayName() {
            return longName != null && !longName.isBlank() ? longName.trim()
                    : shortName == null ? null : shortName.trim();
        }

        public Instant marketTime() {
            return regularMarketTime == null ? null : Instant.ofEpochSecond(regularMarketTime);
        }
    }
}
