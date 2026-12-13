package app.newstracker.rss;

import java.time.Instant;

/** One RSS item. {@code source} is the publisher where the feed says (Google News does). */
public record RssItem(String title, String link, String description, Instant publishedAt, String guid, String source) {
}
