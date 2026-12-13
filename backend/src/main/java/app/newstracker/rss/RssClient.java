package app.newstracker.rss;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;

/** Fetches and parses RSS feeds, politely rate limited. */
@Component
public class RssClient {

    private final RestClient http;
    private final RateLimiter limiter;

    public RssClient(RestClient.Builder builder, AppProperties props) {
        var cfg = props.providers().rss();
        this.limiter = new RateLimiter(Math.max(1, cfg.requestsPerSecond()), Duration.ofSeconds(1));
        this.http = builder.clone().defaultHeader("User-Agent", cfg.userAgent()).build();
    }

    public List<RssItem> fetch(URI url) {
        limiter.acquire();
        byte[] body = http.get().uri(url).retrieve().body(byte[].class);
        return body == null ? List.of() : RssParser.parse(body);
    }
}
