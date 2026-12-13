package app.newstracker.finnhub;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Response shapes for the Finnhub endpoints we use. */
public final class FinnhubModels {

    private FinnhubModels() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SearchResponse(int count, List<SymbolMatch> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SymbolMatch(String description, String displaySymbol, String symbol, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Profile(String ticker, String name, String exchange, String finnhubIndustry, String logo,
                          String weburl, String currency, String country, Double marketCapitalization) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NewsItem(String category, long datetime, String headline, long id, String image,
                           String related, String source, String summary, String url) {

        public Instant publishedAt() {
            return Instant.ofEpochSecond(datetime);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Quote(@JsonProperty("c") double current,
                        @JsonProperty("d") Double change,
                        @JsonProperty("dp") Double percentChange,
                        @JsonProperty("h") double high,
                        @JsonProperty("l") double low,
                        @JsonProperty("o") double open,
                        @JsonProperty("pc") double previousClose,
                        @JsonProperty("t") long timestamp) {
    }
}
