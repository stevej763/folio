package app.folio.feed;

import java.time.Instant;
import java.util.List;

/**
 * One entry in the dashboard feed: a news article or a filing (RNS, Companies House, SEC).
 * {@code key} is unique across both kinds, for the frontend.
 */
public record FeedItem(String key,
                       Kind kind,
                       long id,
                       String title,
                       String url,
                       String source,
                       String summary,
                       /* An AI-written summary of a filing; null if it has none. */
                       String aiSummary,
                       Instant publishedAt,
                       List<CompanyRef> companies,
                       String filingType,
                       String category,
                       boolean noisy,
                       boolean kept) {

    public enum Kind {
        NEWS,
        FILING
    }

    public record CompanyRef(String symbol, String name, Float relevance) {
    }
}
