package app.newstracker.ingest;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import app.newstracker.company.Company;
import app.newstracker.config.AppProperties;
import app.newstracker.market.Market;
import app.newstracker.rss.RssClient;
import app.newstracker.rss.RssItem;

/**
 * Google News search by company name, localised to the UK for London listings. Results are not
 * tagged with a symbol: the relevance scorer keeps only items that actually name the company.
 */
@Component
public class GoogleNewsProvider implements CompanyNewsProvider {

    private static final int MAX_DAYS = 30;

    private final RssClient rss;
    private final String baseUrl;

    public GoogleNewsProvider(RssClient rss, AppProperties props) {
        this.rss = rss;
        this.baseUrl = props.providers().rss().googleNewsBaseUrl();
    }

    @Override
    public String name() {
        return "google-news";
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
        long days = Math.clamp(Duration.between(since, Instant.now()).toDays() + 1, 1, MAX_DAYS);
        String query = "\"" + searchName(company) + "\" when:" + days + "d";
        URI url = UriComponentsBuilder.fromUriString(baseUrl).path("/rss/search")
                .queryParam("q", query)
                .queryParam("hl", uk ? "en-GB" : "en-US")
                .queryParam("gl", uk ? "GB" : "US")
                .queryParam("ceid", uk ? "GB:en" : "US:en")
                .encode()
                .build().toUri();
        return rss.fetch(url).stream()
                .filter(item -> !item.publishedAt().isBefore(since))
                .map(this::toRaw)
                .toList();
    }

    /** The name headlines use: the shortest-but-specific alias ("Vodafone Group"), else the legal name. */
    static String searchName(Company company) {
        return company.getAliases().isEmpty() ? company.getName() : company.getAliases().getFirst();
    }

    private RawArticle toRaw(RssItem item) {
        TitleAndPublisher tp = splitTitle(item.title(), item.source());
        // Google's description just repeats the headline as a link, so it is not kept as a summary.
        return new RawArticle(name(), item.guid(), item.link(), tp.title(), null, tp.publisher(), null,
                item.publishedAt(), List.of(), null);
    }

    record TitleAndPublisher(String title, String publisher) {
    }

    /** "Vodafone shares rise - Sky News" -> ("Vodafone shares rise", "Sky News"). */
    static TitleAndPublisher splitTitle(String title, String source) {
        int dash = title.lastIndexOf(" - ");
        if (dash > 0) {
            String suffix = title.substring(dash + 3).trim();
            if (source == null || source.equalsIgnoreCase(suffix)) {
                return new TitleAndPublisher(title.substring(0, dash).trim(), suffix);
            }
        }
        return new TitleAndPublisher(title, source);
    }
}
