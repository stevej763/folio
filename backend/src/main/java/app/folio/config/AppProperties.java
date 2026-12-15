package app.folio.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(Providers providers, Ingest ingest, MarketData market, List<FeedDef> feeds,
                            Claude claude) {

    public record Providers(Finnhub finnhub, Sec sec, Yahoo yahoo, Gleif gleif, Frankfurter frankfurter, Rss rss,
                            Fca fca, CompaniesHouse companiesHouse, Marketaux marketaux, Guardian guardian,
                            Trading212 trading212) {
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

    /** FCA National Storage Mechanism: RNS and other regulatory announcements, searched by LEI. */
    public record Fca(String searchUrl, String artefactsBaseUrl, int pageSize, int maxPages) {
    }

    /** Companies House public data API (free key, 600 requests per 5 minutes). */
    public record CompaniesHouse(String apiKey, String baseUrl, String documentBaseUrl) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /** Marketaux news API: entity-tagged articles with per-company sentiment. Free plan: 25 requests/day. */
    public record Marketaux(String apiKey, String baseUrl, int articlesPerRequest) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /** Guardian Open Platform content search. Free developer key: 1 call/second, 500/day, non-commercial. */
    public record Guardian(String apiKey, String baseUrl, int namesPerQuery) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /**
     * Trading 212 public API. Each T212 account (Stocks ISA, Invest) has its own key and secret; an account
     * whose key is blank is switched off. {@code interval} and {@code quietInterval} set how often
     * positions sync inside and outside UK business hours; the history ones do the same for orders and dividends.
     */
    public record Trading212(String baseUrl, List<Trading212Account> accounts, java.time.Duration interval,
                             java.time.Duration quietInterval, java.time.Duration historyInterval,
                             java.time.Duration historyQuietInterval) {

        public List<Trading212Account> configuredAccounts() {
            return accounts == null ? List.of() : accounts.stream().filter(Trading212Account::configured).toList();
        }
    }

    public record Trading212Account(app.folio.trading212.BrokerAccount id, String apiKey, String apiSecret) {

        public boolean configured() {
            return id != null && apiKey != null && !apiKey.isBlank() && apiSecret != null && !apiSecret.isBlank();
        }
    }

    /**
     * Claude summaries of RNS filings. Off unless {@code enabled} and an API key is set. {@code backfillDays} is
     * how old a filing can be and still be summarised; the daily caps bound what a day can cost.
     */
    public record Claude(boolean enabled, String apiKey, String baseUrl, String model, int maxInputChars,
                         int maxOutputTokens, int dailyItemCap, long dailyTokenCap, int backfillDays,
                         Triage triage) {

        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /**
     * Claude's relevance judgement and story grouping of news. Off unless {@code enabled} and an API key is set.
     * {@code backfillDays} is how old an article can be and still be judged.
     */
    public record Triage(boolean enabled, long dailyTokenCap, int backfillDays) {
    }

    /** How often each provider polls, keyed by provider name; providers not listed use the default. */
    /**
     * {@code backfillDays} is how far back news goes for a newly added company; filings go back
     * {@code filingBackfillDays}, as results and trading updates are quarterly.
     */
    public record Ingest(boolean enabled, int backfillDays, int filingBackfillDays, java.time.Duration defaultInterval,
                         java.util.Map<String, java.time.Duration> intervals,
                         java.util.Map<String, java.time.Duration> quietIntervals) {

        public java.time.Duration intervalFor(String provider) {
            return intervals == null ? defaultInterval : intervals.getOrDefault(provider, defaultInterval);
        }

        /** Interval outside UK business hours (weekdays 06:45-18:00 London), if the provider slows down then. */
        public java.util.Optional<java.time.Duration> quietIntervalFor(String provider) {
            return java.util.Optional.ofNullable(quietIntervals == null ? null : quietIntervals.get(provider));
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
