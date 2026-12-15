package app.folio.feed;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import app.folio.market.Market;
import app.folio.watchlist.WatchlistStatus;

/**
 * Feed filters. {@code cursor} is the opaque {@code nextCursor} from the previous page.
 */
public record FeedQuery(WatchlistStatus status,
                        Market market,
                        String symbol,
                        Include include,
                        boolean includeNoisy,
                        boolean keptOnly,
                        boolean includeOffTopic,
                        float minRelevance,
                        String text,
                        Cursor cursor,
                        int limit) {

    public enum Include {
        ALL,
        NEWS,
        FILINGS
    }

    /**
     * Keyset position: items are ordered by time (newest first), news before filings at the same
     * instant, then by id descending. Encoded as {@code epochMillis:KIND:id}.
     */
    public record Cursor(Instant at, FeedItem.Kind kind, long id) {

        public String encode() {
            return at.toEpochMilli() + ":" + kind + ":" + id;
        }

        public static Cursor decode(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            try {
                String[] parts = value.split(":");
                return new Cursor(Instant.ofEpochMilli(Long.parseLong(parts[0])), FeedItem.Kind.valueOf(parts[1]),
                        Long.parseLong(parts[2]));
            } catch (RuntimeException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
            }
        }

        static Cursor of(FeedItem item) {
            return new Cursor(item.publishedAt(), item.kind(), item.id());
        }
    }
}
