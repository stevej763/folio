package app.newstracker.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(Providers providers, Ingest ingest, MarketData market) {

    public record Providers(Finnhub finnhub, Sec sec, Yahoo yahoo, Gleif gleif, Frankfurter frankfurter) {
    }

    public record Finnhub(String apiKey, String baseUrl, int requestsPerMinute) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /** SEC EDGAR. A descriptive User-Agent with a contact address is required by the SEC. */
    public record Sec(String userAgent, String dataBaseUrl, String wwwBaseUrl, int requestsPerSecond) {
    }

    /** Unofficial Yahoo Finance endpoints: quotes and company details for London and US listings. */
    public record Yahoo(String chartBaseUrl, String userAgent, int requestsPerSecond) {
    }

    /** GLEIF: Legal Entity Identifiers, used to find a UK company's RNS announcements. */
    public record Gleif(String baseUrl) {
    }

    /** Frankfurter: daily ECB exchange rates. */
    public record Frankfurter(String baseUrl) {
    }

    public record Ingest(boolean enabled, int backfillDays) {
    }

    /** Market context for the dashboard strip (indices and FX, as Yahoo symbols). */
    public record MarketData(List<IndexDef> indices) {
    }

    public record IndexDef(String symbol, String label) {
    }
}
