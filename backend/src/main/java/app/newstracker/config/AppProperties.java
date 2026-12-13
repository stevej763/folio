package app.newstracker.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(Providers providers, Ingest ingest, MarketData market, List<FeedDef> feeds) {

    public record Providers(Finnhub finnhub, Sec sec, Yahoo yahoo, Gleif gleif, Frankfurter frankfurter, Rss rss) {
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

    /** RSS fetching: Yahoo Finance and Google News per company, plus general UK news feeds. */
    public record Rss(String userAgent, int requestsPerSecond, String yahooBaseUrl, String googleNewsBaseUrl) {
    }

    /** How often each provider polls, keyed by provider name; providers not listed use the default. */
    public record Ingest(boolean enabled, int backfillDays, java.time.Duration defaultInterval,
                         java.util.Map<String, java.time.Duration> intervals) {

        public java.time.Duration intervalFor(String provider) {
            return intervals == null ? defaultInterval : intervals.getOrDefault(provider, defaultInterval);
        }
    }

    /** A general news feed (e.g. BBC Business) whose items are matched against every tracked company. */
    public record FeedDef(String id, String url, String publisher) {
    }

    /** Market context for the dashboard strip (indices and FX, as Yahoo symbols). */
    public record MarketData(List<IndexDef> indices) {
    }

    public record IndexDef(String symbol, String label) {
    }
}
