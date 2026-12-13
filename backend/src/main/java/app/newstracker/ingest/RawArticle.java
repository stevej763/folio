package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;

/** An article as fetched from a provider, before dedup and relevance scoring. */
public record RawArticle(String provider,
                         String providerId,
                         String url,
                         String title,
                         String summary,
                         String publisher,
                         String imageUrl,
                         Instant publishedAt,
                         List<TickerTag> tickerTags,
                         String rawJson) {

    /** A ticker the provider says the article is about, with its sentiment score if it gives one. */
    public record TickerTag(String ticker, Float sentiment) {
    }
}
