package app.folio.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import app.folio.IntegrationTest;
import app.folio.companieshouse.CompaniesHouseClient;
import app.folio.fca.FcaNsmClient;
import app.folio.company.Company;
import app.folio.company.CompanyRepository;
import app.folio.filing.Filing;
import app.folio.filing.FilingRepository;
import app.folio.market.Symbols;
import app.folio.news.Article;
import app.folio.news.ArticleRepository;
import app.folio.rss.RssItem;
import app.folio.sec.SecClient.Filings;
import app.folio.sec.SecClient.RecentFilings;
import app.folio.sec.SecClient.Submissions;
import app.folio.watchlist.WatchlistItem;
import app.folio.watchlist.WatchlistRepository;
import app.folio.watchlist.WatchlistStatus;
import io.micrometer.core.instrument.MeterRegistry;

class IngestIntegrationTest extends IntegrationTest {

    @Autowired
    IngestService ingest;

    @Autowired
    CompanyRepository companies;

    @Autowired
    WatchlistRepository watchlist;

    @Autowired
    ArticleRepository articles;

    @Autowired
    FilingRepository filings;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MeterRegistry registry;

    private final Instant recent = Instant.now().minus(Duration.ofHours(2));

    @BeforeEach
    void setUp() {
        Company vod = track("VOD.L", "Vodafone Group Public Limited Company", "GBX", List.of("Vodafone Group", "Vodafone"), null);
        vod.setLei("213800TB53ELEUKM7Q61");
        vod.setCompaniesHouseNumber("01833679");
        companies.save(vod);
        track("AAPL", "Apple Inc.", "USD", List.of("Apple"), "0000320193");
        when(finnhub.isConfigured()).thenReturn(true);

        when(rss.fetch(any(URI.class))).thenAnswer(inv -> {
            String url = inv.getArgument(0).toString();
            if (url.contains("/rss/2.0/headline") && url.contains("s=VOD.L")) {
                return List.of(
                        item("Vodafone completes tower sale", "https://uk.finance.yahoo.com/news/vod-towers", "y1"),
                        item("Old Vodafone story", "https://uk.finance.yahoo.com/news/old", "y0",
                                Instant.now().minus(Duration.ofDays(30))));
            }
            if (url.contains("/rss/search") && url.contains("Vodafone")) {
                return List.of(
                        // Same story syndicated: same headline, different URL -> stored once.
                        new RssItem("Vodafone completes tower sale - Reuters", "https://news.google.com/rss/articles/r1",
                                null, recent.plusSeconds(600), "g1", "Reuters"),
                        // Google matched something that does not name the company in the headline.
                        new RssItem("Telecom stocks drift - FT", "https://news.google.com/rss/articles/r2",
                                null, recent, "g2", "FT"));
            }
            if (url.contains("bbci")) {
                return List.of(
                        item("Apple faces UK competition probe", "https://www.bbc.co.uk/news/business-1", "b1"),
                        item("Interest rates held at 4%", "https://www.bbc.co.uk/news/business-2", "b2"));
            }
            return List.of();
        });
        when(sec.submissions("0000320193")).thenReturn(new Submissions("0000320193", "Apple Inc.", new Filings(
                new RecentFilings(
                        List.of("0000320193-26-000101", "0000320193-26-000102", "0000320193-26-000103"),
                        List.of("8-K", "4", "424B2"),
                        List.of("2026-12-10", "2026-12-10", "2026-12-10"),
                        List.of(recent.toString(), recent.toString(), recent.toString()),
                        List.of("a8k.htm", "xslF345X06/form4.xml", "p.htm"),
                        List.of("8-K", "FORM 4", ""),
                        List.of("2.02,9.01", "", "")))));
    }

    @Test
    void ingestsRnsAndCompaniesHouseForLondonCompanies() {
        Instant old = Instant.now().minus(Duration.ofDays(60));
        when(fcaNsm.byLei(org.mockito.ArgumentMatchers.eq("213800TB53ELEUKM7Q61"), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of(
                new FcaNsmClient.Announcement("d3", "213800TB53ELEUKM7Q61", "VODAFONE", "Q3 Trading Update",
                        "Trading Statement", "Financial Results", "RNS", recent, "NSM/RNS/d3.html"),
                new FcaNsmClient.Announcement("d2", "213800TB53ELEUKM7Q61", "VODAFONE", "Transaction in Own Shares",
                        "Transaction in Own Shares", "Corporate actions", "RNS", recent, "NSM/RNS/d2.html"),
                new FcaNsmClient.Announcement("d1", "213800TB53ELEUKM7Q61", "VODAFONE", "Old news",
                        "Miscellaneous", "Miscellaneous", "RNS", old, "NSM/RNS/d1.html")));
        when(companiesHouse.isConfigured()).thenReturn(true);
        when(companiesHouse.filingHistory("01833679", 50)).thenReturn(List.of(
                new CompaniesHouseClient.FilingItem("tx1", "officers", "AP01", "appoint-person-director-company-with-name-date",
                        java.util.Map.of("officer_name", "Ann Example"), java.time.LocalDate.now(), java.util.Map.of())));

        var rns = ingest.run("fca-rns").orElseThrow();
        assertThat(rns.targets()).isEqualTo(1);
        assertThat(rns.created()).isEqualTo(2);
        var ch = ingest.run("companies-house").orElseThrow();
        assertThat(ch.created()).isEqualTo(1);

        assertThat(filings.findAll()).extracting(Filing::getSource, Filing::getTitle, Filing::isNoisy)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(Filing.Source.FCA_NSM, "Q3 Trading Update", false),
                        org.assertj.core.groups.Tuple.tuple(Filing.Source.FCA_NSM, "Transaction in Own Shares", true),
                        org.assertj.core.groups.Tuple.tuple(Filing.Source.COMPANIES_HOUSE, "Director appointed: Ann Example", false));
        assertThat(filings.findAll()).filteredOn(f -> f.getExternalId().equals("d3"))
                .singleElement().extracting(Filing::getUrl).isEqualTo("https://data.fca.org.uk/artefacts/NSM/RNS/d3.html");
    }

    /** The registry is shared by every test, so these compare before and after. */
    @Test
    void countsArticlesAndFetchesByProvider() {
        double created = articles("yahoo-rss", "created");
        double duplicates = articles("yahoo-rss", "duplicate");
        long fetches = fetches("yahoo-rss", "success");

        var first = ingest.run("yahoo-rss").orElseThrow();
        var second = ingest.run("yahoo-rss").orElseThrow();

        assertThat(first.created()).isPositive();
        assertThat(articles("yahoo-rss", "created") - created).isEqualTo(first.created() + second.created());
        assertThat(articles("yahoo-rss", "duplicate") - duplicates)
                .isEqualTo(first.duplicates() + second.duplicates());
        assertThat(fetches("yahoo-rss", "success") - fetches).isEqualTo(first.targets() + second.targets());
        assertThat(registry.get("folio.ingest.last.success").tag("provider", "yahoo-rss").gauge().value())
                .isPositive();
    }

    @Test
    void countsEachFeedSeparately() {
        double bbc = feedFetches("bbc-business", "success");
        double cityAm = feedFetches("city-am", "error");
        when(rss.fetch(any(URI.class))).thenAnswer(inv -> {
            if (inv.getArgument(0).toString().contains("cityam")) {
                throw new IllegalStateException("boom");
            }
            return List.of();
        });

        ingest.run("uk-feeds");

        assertThat(feedFetches("bbc-business", "success") - bbc).isEqualTo(1);
        assertThat(feedFetches("city-am", "error") - cityAm).isEqualTo(1);
    }

    private double articles(String provider, String outcome) {
        return registry.get("folio.ingest.articles").tags("provider", provider, "outcome", outcome).counter().count();
    }

    private long fetches(String provider, String outcome) {
        return registry.get("folio.ingest.fetch").tags("provider", provider, "outcome", outcome).timer().count();
    }

    private double feedFetches(String feed, String outcome) {
        return registry.get("folio.ingest.feed.fetches").tags("feed", feed, "outcome", outcome).counter().count();
    }

    @Test
    void tooManyRequestsPausesTheProviderInsteadOfHammeringIt() {
        when(rss.fetch(any(URI.class))).thenThrow(org.springframework.web.client.HttpClientErrorException.create(
                org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                new org.springframework.http.HttpHeaders(), "<html>Sorry...</html>".getBytes(), null));

        long limited = fetches("google-news", "rate_limited");

        var first = ingest.run("google-news").orElseThrow();
        assertThat(first.failures()).isEqualTo(1);
        assertThat(fetches("google-news", "rate_limited") - limited).isEqualTo(1);
        assertThat(first.targets()).as("second company skipped once paused").isEqualTo(1);
        assertThat(ingest.providers()).filteredOn(p -> p.name().equals("google-news"))
                .singleElement().satisfies(p -> assertThat(p.pausedUntil()).isAfter(Instant.now().plus(Duration.ofMinutes(50))));
        assertThat(ingest.run("google-news").orElseThrow().targets()).isZero();

        String error = jdbc.queryForObject("select last_error from provider_cursor where provider = 'google-news' limit 1",
                String.class);
        assertThat(error).startsWith("Rate limited; paused until").doesNotContain("<html>");
    }

    @Test
    void marketauxAndGuardianFeedAllTrackedCompaniesAndStayOffWithoutKeys() {
        assertThat(ingest.run("marketaux")).as("no key").isEmpty();
        assertThat(ingest.run("guardian")).as("no key").isEmpty();

        when(marketaux.isConfigured()).thenReturn(true);
        when(marketaux.news(org.mockito.ArgumentMatchers.anyCollection(), any())).thenReturn(List.of(
                new app.folio.marketaux.MarketauxClient.Article("mx1", "Vodafone beats forecasts", "Results ahead",
                        null, "https://example.com/mx1", null, recent, "example.com", List.of(
                        new app.folio.marketaux.MarketauxClient.Entity("VOD.L", "Vodafone", null, "gb", "equity",
                                12.0, 0.42)))));
        when(guardian.isConfigured()).thenReturn(true);
        when(guardian.search(org.mockito.ArgumentMatchers.anyString(), any())).thenReturn(List.of(
                new app.folio.guardian.GuardianClient.Result("g1", "Business", recent,
                        "Apple faces UK competition probe", "https://www.theguardian.com/g1", java.util.Map.of()),
                new app.folio.guardian.GuardianClient.Result("g2", "Business", recent,
                        "Interest rates held", "https://www.theguardian.com/g2", java.util.Map.of())));

        assertThat(ingest.run("marketaux").orElseThrow().created()).isEqualTo(1);
        var g = ingest.run("guardian").orElseThrow();
        assertThat(g.created()).isEqualTo(1);
        assertThat(g.irrelevant()).isEqualTo(1);

        org.mockito.Mockito.verify(marketaux).news(
                org.mockito.ArgumentMatchers.argThat(symbols -> symbols.containsAll(List.of("VOD.L", "AAPL"))), any());
        org.mockito.Mockito.verify(guardian).search(
                org.mockito.ArgumentMatchers.eq("\"Vodafone Group\" OR \"Apple\""), any());

        Float sentiment = jdbc.queryForObject("""
                select ac.provider_sentiment from article_company ac join company c on c.id = ac.company_id
                join article a on a.id = ac.article_id where a.provider = 'marketaux' and c.symbol = 'VOD.L'
                """, Float.class);
        assertThat(sentiment).isEqualTo(0.42f);
    }

    @AfterEach
    void cleanUp() {
        ingest.providers().forEach(p -> ingest.resume(p.name()));
        jdbc.execute("TRUNCATE article_company, article, filing, provider_cursor, watchlist_item, company CASCADE");
    }

    @Test
    void storesLongProviderIdsAndPublisherNames() {
        String providerId = "p".repeat(300);
        String publisher = "n".repeat(300);
        Instant now = Instant.now();

        articles.saveAndFlush(new Article("test", providerId, "https://example.com/long-metadata",
                "a".repeat(64), "Vodafone shares rise", "b".repeat(64), null, publisher, null,
                now, now, null));

        assertThat(jdbc.queryForObject("select length(provider_id) from article", Integer.class))
                .isEqualTo(providerId.length());
        assertThat(jdbc.queryForObject("select length(publisher) from article", Integer.class))
                .isEqualTo(publisher.length());
    }

    @Test
    void ingestsFromEveryProviderAndDedupsAcrossThem() {
        var yahoo = ingest.run("yahoo-rss").orElseThrow();
        assertThat(yahoo.targets()).isEqualTo(2);
        assertThat(yahoo.created()).isEqualTo(1);

        var google = ingest.run("google-news").orElseThrow();
        assertThat(google.created()).isZero();
        assertThat(google.duplicates()).isEqualTo(1);
        assertThat(google.irrelevant()).isEqualTo(1);

        var feeds = ingest.run("uk-feeds").orElseThrow();
        assertThat(feeds.created()).isEqualTo(1);
        assertThat(feeds.irrelevant()).isEqualTo(1);

        // Finnhub is US-only; its client is a mock returning nothing.
        assertThat(ingest.run("finnhub")).hasValueSatisfying(r -> assertThat(r.targets()).isEqualTo(1));

        var sec = ingest.run("sec").orElseThrow();
        assertThat(sec.targets()).isEqualTo(1);
        assertThat(sec.created()).isEqualTo(2);

        assertThat(articles.findAll()).extracting("title")
                .containsExactlyInAnyOrder("Vodafone completes tower sale", "Apple faces UK competition probe");
        Integer vodLinks = jdbc.queryForObject("""
                select count(*) from article_company ac join company c on c.id = ac.company_id
                where c.symbol = 'VOD.L' and ac.match_type = 'PROVIDER_TAG' and ac.relevance > 0.85
                """, Integer.class);
        assertThat(vodLinks).isEqualTo(1);

        assertThat(filings.findAll()).extracting(Filing::getType, Filing::getTitle, Filing::isNoisy)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("8-K", "8-K: Results of operations", false),
                        org.assertj.core.groups.Tuple.tuple("4", "4: Insider transaction", false));

        // A second pass finds nothing new.
        assertThat(ingest.run("yahoo-rss").orElseThrow().created()).isZero();
        assertThat(ingest.run("sec").orElseThrow().created()).isZero();

        Integer failedCursors = jdbc.queryForObject("select count(*) from provider_cursor where last_error is not null",
                Integer.class);
        assertThat(failedCursors).isZero();
        Integer feedCursor = jdbc.queryForObject(
                "select count(*) from provider_cursor where provider = 'uk-feeds' and company_id is null", Integer.class);
        assertThat(feedCursor).isEqualTo(1);
    }

    @Test
    void providerFailureIsRecordedOnTheCursorAndDoesNotStopOtherCompanies() {
        when(rss.fetch(any(URI.class))).thenAnswer(inv -> {
            if (inv.getArgument(0).toString().contains("s=VOD.L")) {
                throw new IllegalStateException("Yahoo said 429");
            }
            return List.of(item("Apple unveils thing", "https://uk.finance.yahoo.com/news/aapl-1", "a1"));
        });

        var summary = ingest.run("yahoo-rss").orElseThrow();

        assertThat(summary.failures()).isEqualTo(1);
        assertThat(summary.created()).isEqualTo(1);
        String error = jdbc.queryForObject("""
                select pc.last_error from provider_cursor pc join company c on c.id = pc.company_id
                where pc.provider = 'yahoo-rss' and c.symbol = 'VOD.L'
                """, String.class);
        assertThat(error).contains("429");
    }

    private Company track(String symbol, String name, String currency, List<String> aliases, String cik) {
        Company company = new Company(Symbols.parse(symbol), name, currency);
        company.setAliases(aliases);
        company.setCik(cik);
        companies.save(company);
        WatchlistItem item = new WatchlistItem(company);
        item.update(WatchlistStatus.WATCHING, null, null, null, null);
        watchlist.save(item);
        return company;
    }

    private RssItem item(String title, String link, String guid) {
        return item(title, link, guid, recent);
    }

    private static RssItem item(String title, String link, String guid, Instant at) {
        return new RssItem(title, link, null, at, guid, null);
    }
}
