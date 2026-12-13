package app.newstracker.sec;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;

/**
 * Client for SEC EDGAR. The SEC requires a descriptive User-Agent with contact details and
 * allows at most 10 requests/second across its hosts; both hosts share one limiter here.
 */
@Component
public class SecClient {

    private final RestClient data;
    private final RestClient www;
    private final RateLimiter limiter;

    public SecClient(RestClient.Builder builder, AppProperties props) {
        var cfg = props.providers().sec();
        String userAgent = cfg.userAgent().replaceAll("^\"|\"$", "");
        this.limiter = new RateLimiter(Math.max(1, cfg.requestsPerSecond()), Duration.ofSeconds(1));
        this.data = builder.clone().baseUrl(cfg.dataBaseUrl()).defaultHeader("User-Agent", userAgent).build();
        this.www = builder.clone().baseUrl(cfg.wwwBaseUrl()).defaultHeader("User-Agent", userAgent).build();
    }

    /** All SEC-registered tickers, keyed by an arbitrary index (the file's own shape). */
    public Map<String, TickerEntry> companyTickers() {
        limiter.acquire();
        return www.get().uri("/files/company_tickers.json")
                .retrieve()
                .body(new org.springframework.core.ParameterizedTypeReference<Map<String, TickerEntry>>() { });
    }

    /** Filing history for a company; {@code cik} must be the 10-digit zero-padded form. */
    public Submissions submissions(String cik) {
        limiter.acquire();
        return data.get().uri("/submissions/CIK{cik}.json", cik).retrieve().body(Submissions.class);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TickerEntry(@JsonProperty("cik_str") long cik, String ticker, String title) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Submissions(String cik, String name, Filings filings) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Filings(RecentFilings recent) {
    }

    /** EDGAR returns parallel arrays: index i across all lists describes one filing. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecentFilings(List<String> accessionNumber,
                                List<String> form,
                                List<String> filingDate,
                                List<String> acceptanceDateTime,
                                List<String> primaryDocument,
                                List<String> primaryDocDescription,
                                List<String> items) {
    }
}
