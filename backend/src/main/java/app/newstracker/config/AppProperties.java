package app.newstracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(Providers providers, Ingest ingest) {

    public record Providers(Finnhub finnhub, Sec sec) {
    }

    public record Finnhub(String apiKey, String baseUrl, int requestsPerMinute) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /** SEC EDGAR. A descriptive User-Agent with a contact address is required by the SEC. */
    public record Sec(String userAgent, String dataBaseUrl, String wwwBaseUrl, int requestsPerSecond) {
    }

    public record Ingest(boolean enabled, int backfillDays) {
    }
}
