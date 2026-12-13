package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.ingest.RawArticle.TickerTag;
import app.newstracker.marketaux.MarketauxClient;
import app.newstracker.marketaux.MarketauxClient.Article;
import app.newstracker.rss.RssParser;

/**
 * Marketaux: one request for all tracked companies, tagged with the companies each article is about
 * and a sentiment score per company (-1 to +1). The free plan returns few articles, so this supplements
 * the other sources rather than replacing them.
 */
@Component
public class MarketauxNewsProvider implements FeedNewsProvider {

    private final MarketauxClient marketaux;

    public MarketauxNewsProvider(MarketauxClient marketaux) {
        this.marketaux = marketaux;
    }

    @Override
    public String name() {
        return "marketaux";
    }

    @Override
    public boolean isEnabled() {
        return marketaux.isConfigured();
    }

    @Override
    public List<RawArticle> fetchAll(Instant since, List<Company> tracked) {
        // Symbols as stored (VOD.L, AAPL): to be confirmed against Marketaux's entity search once a key exists.
        List<String> symbols = tracked.stream().map(Company::getSymbol).toList();
        return marketaux.news(symbols, since).stream()
                .filter(a -> a.publishedAt() != null && !a.publishedAt().isBefore(since))
                .map(this::toRaw)
                .toList();
    }

    private RawArticle toRaw(Article a) {
        List<TickerTag> tags = a.entities() == null ? List.of() : a.entities().stream()
                .filter(e -> e.symbol() != null)
                .map(e -> new TickerTag(e.symbol(), e.sentimentScore() == null ? null : e.sentimentScore().floatValue()))
                .toList();
        String summary = a.description() != null && !a.description().isBlank() ? a.description() : a.snippet();
        return new RawArticle(name(), a.uuid(), a.url(), a.title(), RssParser.plainText(summary), a.source(),
                a.imageUrl(), a.publishedAt(), tags, null);
    }
}
