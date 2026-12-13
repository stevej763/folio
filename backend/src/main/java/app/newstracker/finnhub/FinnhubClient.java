package app.newstracker.finnhub;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;
import app.newstracker.finnhub.FinnhubModels.NewsItem;
import app.newstracker.finnhub.FinnhubModels.Profile;
import app.newstracker.finnhub.FinnhubModels.Quote;
import app.newstracker.finnhub.FinnhubModels.SearchResponse;
import app.newstracker.finnhub.FinnhubModels.SymbolMatch;

/**
 * Thin client for the Finnhub REST API. The free tier gives profiles, news and quotes for US companies
 * only; symbol search covers all exchanges. The API key goes in a header, not the URL,
 * so it never ends up in logs. All calls share one rate limiter.
 */
@Component
public class FinnhubClient {

    private final RestClient http;
    private final RateLimiter limiter;
    private final boolean configured;

    public FinnhubClient(RestClient.Builder builder, AppProperties props) {
        var cfg = props.providers().finnhub();
        this.configured = cfg.configured();
        this.limiter = new RateLimiter(Math.max(1, cfg.requestsPerMinute()), Duration.ofMinutes(1));
        this.http = builder.clone()
                .baseUrl(cfg.baseUrl())
                .defaultHeader("X-Finnhub-Token", configured ? cfg.apiKey().strip() : "")
                .build();
    }

    public boolean isConfigured() {
        return configured;
    }

    /** Symbols on any exchange matching a free-text query (name or ticker). Works on the free tier for London. */
    public List<SymbolMatch> search(String query) {
        SearchResponse response = get(SearchResponse.class, "/search?q={q}", query);
        return response == null || response.result() == null ? List.of() : response.result();
    }

    /** Company profile; empty when Finnhub does not know the symbol. */
    public Optional<Profile> profile(String symbol) {
        Profile profile = get(Profile.class, "/stock/profile2?symbol={symbol}", symbol);
        return Optional.ofNullable(profile).filter(p -> p.ticker() != null && !p.ticker().isBlank());
    }

    /** Company news between two dates (inclusive, day granularity). */
    public List<NewsItem> companyNews(String symbol, LocalDate from, LocalDate to) {
        NewsItem[] items = get(NewsItem[].class, "/company-news?symbol={symbol}&from={from}&to={to}",
                symbol, from.toString(), to.toString());
        return items == null ? List.of() : List.of(items);
    }

    /** Latest quote; empty when the symbol is unknown (Finnhub returns all zeros). */
    public Optional<Quote> quote(String symbol) {
        Quote quote = get(Quote.class, "/quote?symbol={symbol}", symbol);
        return Optional.ofNullable(quote).filter(q -> q.timestamp() > 0);
    }

    private <T> T get(Class<T> type, String uri, Object... vars) {
        if (!configured) {
            throw new IllegalStateException("FINNHUB_API_KEY is not configured");
        }
        limiter.acquire();
        return http.get().uri(uri, vars).retrieve().body(type);
    }
}
