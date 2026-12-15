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
                       boolean kept,
                       /* Later reports of the same story, oldest first; this item is the earliest. */
                       List<Member> also,
                       /* True while the AI has still to judge a news item against a company shown on it. */
                       boolean aiPending) {

    public enum Kind {
        NEWS,
        FILING
    }

    /** {@code aiRelevance} is the AI's judgement of a news item against the company; null if not judged. */
    public record CompanyRef(String symbol, String name, Float relevance, String aiRelevance) {
    }

    public record Member(long id, String title, String url, String source, Instant publishedAt) {
    }

    FeedItem withAlso(List<Member> others) {
        return new FeedItem(key, kind, id, title, url, source, summary, aiSummary, publishedAt, companies,
                filingType, category, noisy, kept, others, aiPending);
    }
}
