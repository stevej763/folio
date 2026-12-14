package app.folio.ingest;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import app.folio.company.Company;
import app.folio.ingest.RelevanceScorer.Match;
import app.folio.news.Article;
import app.folio.news.ArticleCompany;
import app.folio.news.ArticleCompany.Key;
import app.folio.news.ArticleCompanyRepository;
import app.folio.news.ArticleRepository;
import app.folio.news.PublisherBlocklist;

/**
 * Stores fetched articles: keeps only those about a tracked company, recognises duplicates (same
 * canonical URL, or the same headline syndicated within a day) and merges their company links.
 */
@Service
public class ArticleStore {

    private static final Logger log = LoggerFactory.getLogger(ArticleStore.class);

    /** The same headline within this window is treated as one syndicated story. */
    static final Duration SYNDICATION_WINDOW = Duration.ofHours(24);
    /** Short headlines ("Stocks to watch") are too generic to dedup on. */
    static final int MIN_TITLE_LENGTH_FOR_DEDUP = 25;

    private final ArticleRepository articles;
    private final ArticleCompanyRepository links;
    private final RelevanceScorer scorer;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final PublisherBlocklist blocklist;

    public ArticleStore(ArticleRepository articles, ArticleCompanyRepository links, RelevanceScorer scorer,
                        TransactionTemplate tx, ApplicationEventPublisher events, PublisherBlocklist blocklist) {
        this.articles = articles;
        this.links = links;
        this.scorer = scorer;
        this.tx = tx;
        this.events = events;
        this.blocklist = blocklist;
    }

    public record Result(int fetched, int created, int duplicates, int irrelevant, int blocked) {
    }

    public Result store(List<RawArticle> fetched, List<Company> companies) {
        List<Long> createdIds = new ArrayList<>();
        int duplicates = 0;
        int irrelevant = 0;
        int blocked = 0;
        for (RawArticle raw : fetched) {
            if (blocklist.isBlocked(raw.publisher())) {
                blocked++;
                continue;
            }
            // Links are shown to the user, so only https ones are kept.
            if (raw.title() == null || raw.title().isBlank() || !ArticleKeys.isHttpsUrl(raw.url())) {
                irrelevant++;
                continue;
            }
            Map<Company, Match> matches = scorer.score(raw, companies);
            if (matches.isEmpty()) {
                irrelevant++;
                continue;
            }
            try {
                Long createdId = tx.execute(status -> storeOne(raw, matches));
                if (createdId != null) {
                    createdIds.add(createdId);
                } else {
                    duplicates++;
                }
            } catch (DataIntegrityViolationException e) {
                // Another run inserted the same URL at the same moment: it is a duplicate.
                log.debug("Concurrent insert of {}: {}", raw.url(), e.getMessage());
                duplicates++;
            }
        }
        if (!createdIds.isEmpty()) {
            events.publishEvent(new ArticlesIngested(List.copyOf(createdIds)));
        }
        return new Result(fetched.size(), createdIds.size(), duplicates, irrelevant, blocked);
    }

    /** Returns the new article's id, or null when it was a duplicate. */
    private Long storeOne(RawArticle raw, Map<Company, Match> matches) {
        String canonicalUrl = ArticleKeys.canonicalUrl(raw.url());
        String urlHash = ArticleKeys.sha256(canonicalUrl);
        String normalizedTitle = ArticleKeys.normalizeTitle(raw.title());
        String titleHash = ArticleKeys.sha256(normalizedTitle);

        Optional<Article> existing = articles.findByUrlHash(urlHash);
        if (existing.isEmpty() && normalizedTitle.length() >= MIN_TITLE_LENGTH_FOR_DEDUP) {
            existing = articles.findFirstByTitleNormHashAndPublishedAtBetween(titleHash,
                    raw.publishedAt().minus(SYNDICATION_WINDOW), raw.publishedAt().plus(SYNDICATION_WINDOW));
        }
        if (existing.isPresent()) {
            link(existing.get().getId(), matches);
            return null;
        }

        Article article = articles.save(new Article(raw.provider(), raw.providerId(), raw.url(), urlHash,
                raw.title().trim(), titleHash, blankToNull(raw.summary()), blankToNull(raw.publisher()),
                blankToNull(raw.imageUrl()), raw.publishedAt(), Instant.now(), raw.rawJson()));
        link(article.getId(), matches);
        return article.getId();
    }

    private void link(Long articleId, Map<Company, Match> matches) {
        matches.forEach((company, match) -> {
            Key key = new Key(articleId, company.getId());
            links.findById(key).ifPresentOrElse(
                    existing -> existing.mergeWith(match.type(), match.relevance(), match.sentiment()),
                    () -> links.save(new ArticleCompany(articleId, company.getId(), match.type(),
                            match.relevance(), match.sentiment())));
        });
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
