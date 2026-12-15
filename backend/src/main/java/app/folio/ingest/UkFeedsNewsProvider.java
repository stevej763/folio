package app.folio.ingest;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import app.folio.company.Company;
import app.folio.config.AppProperties;
import app.folio.config.AppProperties.FeedDef;
import app.folio.rss.RssClient;
import app.folio.rss.RssParser;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** General UK business feeds (BBC, City A.M., Motley Fool UK) configured under app.feeds. */
@Component
public class UkFeedsNewsProvider implements FeedNewsProvider {

    private static final Logger log = LoggerFactory.getLogger(UkFeedsNewsProvider.class);

    private final RssClient rss;
    private final List<FeedDef> feeds;

    private final MeterRegistry registry;

    public UkFeedsNewsProvider(RssClient rss, AppProperties props, MeterRegistry registry) {
        this.rss = rss;
        this.feeds = props.feeds() == null ? List.of() : props.feeds();
        this.registry = registry;
        for (FeedDef feed : feeds) {
            fetches(feed, "success");
            fetches(feed, "error");
        }
    }

    /** Per feed, because one failing feed doesn't fail the run. */
    private Counter fetches(FeedDef feed, String outcome) {
        return registry.counter("folio.ingest.feed.fetches", "feed", feed.id(), "outcome", outcome);
    }

    @Override
    public String name() {
        return "uk-feeds";
    }

    @Override
    public boolean isEnabled() {
        return !feeds.isEmpty();
    }

    @Override
    public List<RawArticle> fetchAll(Instant since, List<Company> tracked) {
        List<RawArticle> articles = new ArrayList<>();
        int failures = 0;
        for (FeedDef feed : feeds) {
            try {
                rss.fetch(URI.create(feed.url())).stream()
                        .filter(item -> !item.publishedAt().isBefore(since))
                        .map(item -> new RawArticle(name(), item.guid(), item.link(), item.title(),
                                RssParser.plainText(item.description()), feed.publisher(), null,
                                item.publishedAt(), List.of(), null))
                        .forEach(articles::add);
                fetches(feed, "success").increment();
            } catch (RuntimeException e) {
                failures++;
                fetches(feed, "error").increment();
                log.warn("Feed {} failed: {}", feed.id(), e.getMessage());
            }
        }
        if (failures == feeds.size() && !feeds.isEmpty()) {
            throw new IllegalStateException("All " + failures + " feeds failed");
        }
        return articles;
    }
}
