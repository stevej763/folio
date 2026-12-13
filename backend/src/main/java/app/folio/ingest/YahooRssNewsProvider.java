package app.folio.ingest;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import app.folio.company.Company;
import app.folio.config.AppProperties;
import app.folio.ingest.RawArticle.TickerTag;
import app.folio.market.Market;
import app.folio.rss.RssClient;
import app.folio.rss.RssItem;
import app.folio.rss.RssParser;

/** Yahoo Finance's per-symbol headline feed. Works for London (VOD.L) and US listings. */
@Component
public class YahooRssNewsProvider implements CompanyNewsProvider {

    private final RssClient rss;
    private final String baseUrl;

    public YahooRssNewsProvider(RssClient rss, AppProperties props) {
        this.rss = rss;
        this.baseUrl = props.providers().rss().yahooBaseUrl();
    }

    @Override
    public String name() {
        return "yahoo-rss";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public boolean supports(Company company) {
        return true;
    }

    @Override
    public List<RawArticle> fetch(Company company, Instant since) {
        boolean uk = company.getMarket() == Market.UK;
        URI url = UriComponentsBuilder.fromUriString(baseUrl).path("/rss/2.0/headline")
                .queryParam("s", company.getSymbol())
                .queryParam("region", uk ? "GB" : "US")
                .queryParam("lang", uk ? "en-GB" : "en-US")
                .build().toUri();
        return rss.fetch(url).stream()
                .filter(item -> !item.publishedAt().isBefore(since))
                .map(item -> toRaw(item, company))
                .toList();
    }

    private RawArticle toRaw(RssItem item, Company company) {
        // The feed is per symbol, so every item is tagged with the company it was fetched for.
        return new RawArticle(name(), item.guid(), item.link(), item.title(), RssParser.plainText(item.description()),
                "Yahoo Finance", null, item.publishedAt(), List.of(new TickerTag(company.getSymbol(), null)), null);
    }
}
