package app.folio.news;

import static org.assertj.core.api.Assertions.assertThat;
import static app.folio.TestCsrf.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;
import app.folio.company.Company;
import app.folio.company.CompanyRepository;
import app.folio.ingest.ArticleStore;
import app.folio.ingest.RawArticle;
import app.folio.market.Symbols;

@WithMockUser
class BlocklistAndRetentionTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ArticleStore store;

    @Autowired
    ArticleRetention retention;

    @Autowired
    PublisherBlocklist blocklist;

    @Autowired
    CompanyRepository companies;

    private Company vodafone;

    @BeforeEach
    void setUp() {
        vodafone = new Company(Symbols.parse("VOD.L"), "Vodafone Group Public Limited Company", "GBX");
        vodafone.setAliases(List.of("Vodafone"));
        companies.save(vodafone);
        jdbc.update("insert into watchlist_item (company_id, status) values (?, 'WATCHING')", vodafone.getId());
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("TRUNCATE article_company, article, filing, provider_cursor, watchlist_item, company CASCADE");
        jdbc.update("delete from blocked_publisher where name_key not in ('stockinvest.us', 'traders union')");
        blocklist.reload();
    }

    @Test
    void seededSpamPublishersAreSkippedAtIngestion() {
        var result = store.store(List.of(
                raw("Vodafone Group Stock Price Forecast. Should You Buy VOD?", "  stockinvest.US ", "https://x/1"),
                raw("Vodafone completes tower sale", "Reuters", "https://x/2")), List.of(vodafone));

        assertThat(result.blocked()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(jdbc.queryForList("select publisher from article", String.class)).containsExactly("Reuters");
    }

    @Test
    void articlesWithoutAnHttpsLinkAreNotStored() {
        var result = store.store(List.of(
                raw("Vodafone completes tower sale", "Reuters", "http://example.com/plain"),
                raw("Vodafone shares rise", "Reuters", "javascript:alert(document.cookie)"),
                raw("Vodafone sells towers", "FT", "https://example.com/secure")), List.of(vodafone));

        assertThat(result.created()).isEqualTo(1);
        assertThat(result.irrelevant()).isEqualTo(2);
        assertThat(jdbc.queryForList("select url from article", String.class))
                .containsExactly("https://example.com/secure");
    }

    @Test
    void blockingHidesAlreadyStoredArticlesAndUnblockingBringsThemBack() throws Exception {
        store.store(List.of(raw("Vodafone shares rise", "Wisevoter", "https://x/3")), List.of(vodafone));
        mvc.perform(get("/api/feed")).andExpect(jsonPath("$.items.length()").value(1));

        String created = mvc.perform(post("/api/admin/blocked-publishers").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Wisevoter\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/admin/blocked-publishers").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"WISEVOTER \"}"))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/feed")).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/admin/storage")).andExpect(jsonPath("$.blockedArticlesStored").value(1));

        long id = Long.parseLong(created.replaceAll(".*\"id\":(\\d+).*", "$1"));
        mvc.perform(delete("/api/admin/blocked-publishers/" + id).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/feed")).andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get("/api/admin/blocked-publishers"))
                .andExpect(jsonPath("$[*].name").value(org.hamcrest.Matchers.containsInAnyOrder("StockInvest.us", "Traders Union")));
    }

    @Test
    void keepFlagAndKeptOnlyFilter() throws Exception {
        store.store(List.of(raw("Vodafone shares rise", "Reuters", "https://x/4"),
                raw("Vodafone sells towers", "FT", "https://x/5")), List.of(vodafone));
        long id = jdbc.queryForObject("select id from article where publisher = 'Reuters'", Long.class);

        mvc.perform(put("/api/articles/" + id + "/keep").with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/feed?keptOnly=true"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].kept").value(true));

        mvc.perform(delete("/api/articles/" + id + "/keep").with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/feed?keptOnly=true")).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(put("/api/articles/999999/keep").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void retentionDeletesOldArticlesUnlessKept() throws Exception {
        Instant sevenMonthsAgo = ZonedDateTime.now(ZoneOffset.UTC).minusMonths(7).toInstant();
        long oldId = article("Old Vodafone story", sevenMonthsAgo, false);
        long keptId = article("Old but kept Vodafone story", sevenMonthsAgo, true);
        long recentId = article("Recent Vodafone story", Instant.now().minus(Duration.ofDays(30)), false);

        var run = retention.prune();

        assertThat(run.deleted()).isEqualTo(1);
        assertThat(jdbc.queryForList("select id from article", Long.class)).containsExactlyInAnyOrder(keptId, recentId);
        assertThat(jdbc.queryForObject("select count(*) from article_company where article_id = ?", Integer.class, oldId))
                .isZero();
        mvc.perform(get("/api/admin/storage"))
                .andExpect(jsonPath("$.articles").value(2))
                .andExpect(jsonPath("$.keptArticles").value(1))
                .andExpect(jsonPath("$.retention.months").value(6))
                .andExpect(jsonPath("$.retention.lastRun.deleted").value(1));
    }

    private long article(String title, Instant publishedAt, boolean kept) {
        Long id = jdbc.queryForObject("""
                insert into article (provider, url, url_hash, title, title_norm_hash, published_at, kept)
                values ('test', ?, ?, ?, ?, ?, ?) returning id
                """, Long.class, "https://x/" + title.hashCode(), "u" + title.hashCode(), title, "t" + title.hashCode(),
                Timestamp.from(publishedAt), kept);
        jdbc.update("insert into article_company (article_id, company_id, match_type, relevance) values (?, ?, 'KEYWORD', 0.9)",
                id, vodafone.getId());
        return id;
    }

    private static RawArticle raw(String title, String publisher, String url) {
        return new RawArticle("test", null, url, title, null, publisher, null, Instant.now(), List.of(), null);
    }
}
