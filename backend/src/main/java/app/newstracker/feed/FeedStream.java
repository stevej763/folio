package app.newstracker.feed;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import app.newstracker.ingest.ArticlesIngested;
import app.newstracker.ingest.FilingsIngested;

/**
 * Server-sent events for the live ticker: every newly stored relevant article or non-routine filing
 * is pushed to all open dashboards as an "item" event. Browsers reconnect automatically.
 */
@Component
public class FeedStream {

    private static final Logger log = LoggerFactory.getLogger(FeedStream.class);
    private static final Duration TIMEOUT = Duration.ofMinutes(30);
    /** Same threshold the dashboard uses by default, so the ticker does not show weak matches. */
    static final float LIVE_MIN_RELEVANCE = 0.3f;

    private final FeedService feed;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public FeedStream(FeedService feed) {
        this.feed = feed;
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(TIMEOUT.toMillis());
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        send(emitter, SseEmitter.event().name("ready").data("ok"));
        return emitter;
    }

    int subscribers() {
        return emitters.size();
    }

    // fallbackExecution: article batches are announced outside a transaction.
    @TransactionalEventListener(fallbackExecution = true)
    void onArticles(ArticlesIngested event) {
        if (!emitters.isEmpty()) {
            broadcast(feed.articles(event.articleIds(), LIVE_MIN_RELEVANCE));
        }
    }

    @TransactionalEventListener(fallbackExecution = true)
    void onFilings(FilingsIngested event) {
        if (!emitters.isEmpty()) {
            broadcast(feed.filings(event.filingIds()));
        }
    }

    /** Keeps proxies from closing idle connections. */
    @Scheduled(fixedDelay = 25_000)
    void heartbeat() {
        emitters.forEach(e -> send(e, SseEmitter.event().comment("keep-alive")));
    }

    private void broadcast(List<FeedItem> items) {
        for (FeedItem item : items) {
            emitters.forEach(e -> send(e, SseEmitter.event().name("item").id(item.key())
                    .data(item, MediaType.APPLICATION_JSON)));
        }
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            log.debug("Dropping SSE subscriber: {}", e.getMessage());
            emitters.remove(emitter);
        }
    }
}
