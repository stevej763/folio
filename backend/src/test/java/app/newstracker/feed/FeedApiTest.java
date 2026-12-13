package app.newstracker.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import app.newstracker.IntegrationTest;
import app.newstracker.ingest.ArticlesIngested;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WithMockUser
class FeedApiTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    ApplicationEventPublisher events;

    private final Instant t0 = Instant.parse("2026-12-11T07:00:00Z");
    private long vod;
    private long aapl;

    @BeforeEach
    void seed() {
        vod = company("VOD.L", "Vodafone Group Public Limited Company", "UK", "OWNED");
        aapl = company("AAPL", "Apple Inc.", "US", "WATCHING");

        // Same instant for a news item and an RNS, to exercise cursor tie-breaking.
        article(1, "Vodafone completes tower sale", t0, vod, 0.9f);
        article(2, "Apple unveils new chip", t0.minusSeconds(60), aapl, 0.6f);
        article(3, "Telecom round-up mentions Vodafone", t0.minusSeconds(120), vod, 0.15f);
        filing(1, vod, "FCA_NSM", "Trading Statement", "Q3 Trading Update", t0, false);
        filing(2, vod, "FCA_NSM", "Transaction in Own Shares", "Transaction in Own Shares", t0.minusSeconds(30), true);
        filing(3, aapl, "SEC", "8-K", "8-K: Results of operations", t0.minusSeconds(90), false);
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("TRUNCATE article_company, article, filing, provider_cursor, watchlist_item, company CASCADE");
    }

    @Test
    void mergesNewsAndFilingsNewestFirstHidingRoutineAndWeakMatches() throws Exception {
        JsonNode page = feed("");
        assertThat(keys(page)).containsExactly("news-1", "filing-1", "news-2", "filing-3");
        JsonNode first = page.get("items").get(0);
        assertThat(first.get("companies").get(0).get("symbol").asString()).isEqualTo("VOD.L");
        assertThat(page.get("items").get(1).get("source").asString()).isEqualTo("RNS");
        assertThat(page.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void filters() throws Exception {
        assertThat(keys(feed("status=OWNED"))).containsExactly("news-1", "filing-1");
        assertThat(keys(feed("symbol=aapl"))).containsExactly("news-2", "filing-3");
        assertThat(keys(feed("market=UK"))).containsExactly("news-1", "filing-1");
        assertThat(keys(feed("include=FILINGS&includeNoisy=true"))).containsExactly("filing-1", "filing-2", "filing-3");
        assertThat(keys(feed("minRelevance=0"))).contains("news-3");
        assertThat(keys(feed("q=tower"))).containsExactly("news-1");
    }

    @Test
    void pagesWithoutGapsOrRepeatsAcrossKinds() throws Exception {
        List<String> seen = new ArrayList<>();
        String cursor = null;
        do {
            JsonNode page = feed("limit=1&includeNoisy=true&minRelevance=0" + (cursor == null ? "" : "&cursor=" + cursor));
            seen.addAll(keys(page));
            cursor = page.get("nextCursor").isNull() ? null : page.get("nextCursor").asString();
        } while (cursor != null);
        assertThat(seen).containsExactly("news-1", "filing-1", "filing-2", "news-2", "filing-3", "news-3");
    }

    @Test
    void pushesNewArticlesToLiveSubscribers() throws Exception {
        MvcResult stream = mvc.perform(get("/api/feed/stream")).andExpect(request().asyncStarted()).andReturn();

        events.publishEvent(new ArticlesIngested(List.of(1L, 3L)));

        String body = stream.getResponse().getContentAsString();
        assertThat(body).contains("event:ready").contains("event:item").contains("Vodafone completes tower sale");
        // Article 3 is below the live relevance threshold.
        assertThat(body).doesNotContain("Telecom round-up");
    }

    private JsonNode feed(String params) throws Exception {
        String body = mvc.perform(get("/api/feed?" + params)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private static List<String> keys(JsonNode page) {
        List<String> keys = new ArrayList<>();
        page.get("items").forEach(i -> keys.add(i.get("key").asString()));
        return keys;
    }

    private long company(String symbol, String name, String market, String status) {
        Long id = jdbc.queryForObject("""
                insert into company (symbol, base_symbol, market, country, currency, name)
                values (?, ?, ?, ?, ?, ?) returning id
                """, Long.class, symbol, symbol.replace(".L", ""), market, market.equals("UK") ? "GB" : "US",
                market.equals("UK") ? "GBX" : "USD", name);
        jdbc.update("insert into watchlist_item (company_id, status) values (?, ?)", id, status);
        return id;
    }

    private void article(long id, String title, Instant at, long companyId, float relevance) {
        jdbc.update("""
                insert into article (id, provider, url, url_hash, title, title_norm_hash, publisher, published_at)
                values (?, 'test', ?, ?, ?, ?, 'Test News', ?)
                """, id, "https://x/" + id, "u" + id, title, "t" + id, Timestamp.from(at));
        jdbc.update("insert into article_company (article_id, company_id, match_type, relevance) values (?, ?, 'KEYWORD', ?)",
                id, companyId, relevance);
    }

    private void filing(long id, long companyId, String source, String type, String title, Instant at, boolean noisy) {
        jdbc.update("""
                insert into filing (id, company_id, source, external_id, type, title, url, filed_at, noisy)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, companyId, source, "e" + id, type, title, "https://f/" + id, Timestamp.from(at), noisy);
    }
}
