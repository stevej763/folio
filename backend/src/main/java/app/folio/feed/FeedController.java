package app.folio.feed;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import app.folio.feed.FeedQuery.Cursor;
import app.folio.feed.FeedQuery.Include;
import app.folio.market.Market;
import app.folio.market.Symbols;
import app.folio.watchlist.WatchlistStatus;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/feed")
public class FeedController {

    private static final int MAX_LIMIT = 100;

    private final FeedService feed;
    private final FeedStream stream;

    public FeedController(FeedService feed, FeedStream stream) {
        this.feed = feed;
        this.stream = stream;
    }

    /**
     * Newest first. {@code include}: ALL, NEWS or FILINGS. Routine filings (buyback notices etc.) are
     * hidden unless {@code includeNoisy}. Text search ({@code q}) covers news only. The default
     * {@code minRelevance} keeps articles that name the company; 0.5 adds items a provider merely
     * tagged with it, 0.3 adds summary-only mentions.
     * News the AI rates as only a passing mention of, or not about, every company it would show on is hidden
     * unless {@code includeOffTopic} or {@code keptOnly}.
     */
    @GetMapping
    public FeedService.Page feed(@RequestParam(required = false) WatchlistStatus status,
                                 @RequestParam(required = false) Market market,
                                 @RequestParam(required = false) String symbol,
                                 @RequestParam(defaultValue = "ALL") Include include,
                                 @RequestParam(defaultValue = "false") boolean includeNoisy,
                                 @RequestParam(defaultValue = "false") boolean keptOnly,
                                 @RequestParam(defaultValue = "false") boolean includeOffTopic,
                                 @RequestParam(defaultValue = "0.6") float minRelevance,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(required = false) String cursor,
                                 @RequestParam(defaultValue = "30") int limit) {
        return feed.feed(new FeedQuery(status, market, symbol == null ? null : Symbols.parse(symbol).symbol(), include,
                includeNoisy, keptOnly, includeOffTopic, minRelevance,
                q, Cursor.decode(cursor), Math.clamp(limit, 1, MAX_LIMIT)));
    }

    @GetMapping("/stream")
    public SseEmitter stream(HttpServletResponse response) {
        // Tell nginx-style reverse proxies not to buffer the stream, or events arrive in bursts.
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        return stream.subscribe();
    }
}
