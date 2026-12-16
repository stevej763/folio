package app.folio.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;
import app.folio.summary.ClaudeClient;

@WithMockUser
class TriageSweeperTest extends IntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T09:00:00Z");
    private static final String SALE = "Vodafone agrees sale of Italian business to Swisscom";

    @Autowired
    TriageSweeper sweeper;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    private long vod;

    @BeforeEach
    void seed() {
        sweeper.use(Clock.fixed(NOW, ZoneOffset.UTC));
        when(claude.configured()).thenReturn(true);
        jdbc.update("update ai_settings set news_triage = true");
        vod = jdbc.queryForObject("insert into company (symbol, base_symbol, market, country, currency, name)"
                + " values ('VOD.L', 'VOD', 'UK', 'GB', 'GBX', 'Vodafone Group') returning id", Long.class);
        jdbc.update("insert into watchlist_item (company_id, status) values (?, 'OWNED')", vod);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("update ai_settings set news_triage = false");
        sweeper.use(Clock.systemUTC());
        jdbc.execute("TRUNCATE triage_call, article_company, article, watchlist_item, company CASCADE");
    }

    @Test
    void judgesAndGroupsInOneRequestAndNeverAsksAgain() throws Exception {
        article(1, SALE, 5);
        article(2, "Swisscom to buy Vodafone Italy in eight billion euro deal", 4);
        article(3, "FTSE closes higher as miners and banks rally", 3);
        // Too weak a match to be shown, and too old.
        article(4, "Markets wrap: a long list of movers today", 2, 0.15f);
        article(5, "Vodafone announced something a long while ago", 24 * 3);
        reply("""
                {"articles":[{"id":"A1","relevance":"MAIN","story":"A1"},
                             {"id":"A2","relevance":"main","story":"A1"},
                             {"id":"A3","relevance":"MENTION","story":"A3"}]}""");

        sweeper.sweep();
        sweeper.sweep();

        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(claude, times(1)).completeJson(anyString(), sent.capture(), anyInt(), anyMap());
        assertThat(sent.getValue()).startsWith("Company: Vodafone Group (VOD.L)")
                .contains("A1: " + SALE, "A3: FTSE closes").doesNotContain("A4:");
        assertThat(judgement(1)).containsEntry("ai_relevance", "MAIN").containsEntry("story_id", 1L);
        assertThat(judgement(2)).containsEntry("ai_relevance", "MAIN").containsEntry("story_id", 1L);
        assertThat(judgement(3)).containsEntry("ai_relevance", "MENTION").containsEntry("story_id", 3L);
        assertThat(judgement(4)).containsEntry("ai_relevance", null);
        assertThat(judgement(5)).containsEntry("ai_relevance", null);
        mvc.perform(get("/api/admin/triage")).andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(0))
                .andExpect(jsonPath("$.today.articles").value(3))
                .andExpect(jsonPath("$.today.estimatedCostUsd").value(0.000125));
    }

    @Test
    void groupsNearIdenticalHeadlinesWithoutAsking() {
        article(1, SALE, 5);
        article(2, "Vodafone agrees sale of its Italian business to Swisscom", 4);
        reply("""
                {"articles":[{"id":"A1","relevance":"MAIN","story":"A1"}]}""");
        sweeper.sweep();
        assertThat(judgement(2)).containsEntry("ai_relevance", "MAIN").containsEntry("story_id", 1L);

        article(3, SALE + " - update", 1);
        sweeper.sweep();

        assertThat(judgement(3)).containsEntry("story_id", 1L);
        verify(claude, times(1)).completeJson(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void offersKnownStoriesAndIgnoresReferencesItWasNotGiven() {
        article(1, SALE, 5);
        reply("""
                {"articles":[{"id":"A1","relevance":"MAIN","story":"A1"}]}""");
        sweeper.sweep();
        article(2, "Swisscom to buy Vodafone Italy in eight billion euro deal", 2);
        article(3, "Vodafone appoints a new chief financial officer", 1);
        reply("""
                {"articles":[{"id":"A1","relevance":"MAIN","story":"S1"},{"id":"A2","relevance":"MAIN","story":"S9"}]}""");

        sweeper.sweep();

        assertThat(judgement(2)).containsEntry("story_id", 1L);
        assertThat(judgement(3)).containsEntry("story_id", 3L);
    }

    @Test
    void keepsTheStoryAnArticleAlreadyHasForAnotherCompany() {
        article(1, SALE, 5);
        article(2, "Vodafone agrees sale of its Italian business to Swisscom", 4);
        jdbc.update("update article set story_id = 99 where id = 1");
        reply("""
                {"articles":[{"id":"A1","relevance":"MAIN","story":"A1"}]}""");

        sweeper.sweep();

        assertThat(judgement(1)).containsEntry("story_id", 99L);
        assertThat(judgement(2)).containsEntry("story_id", 99L);
    }

    @Test
    void marksNewsAsWaitingOnlyWhileItStillWillBeJudged() throws Exception {
        article(1, SALE, 1);
        article(2, "Vodafone announced something a long while ago", 24 * 3);
        mvc.perform(get("/api/feed?include=NEWS"))
                .andExpect(jsonPath("$.items[0].aiPending").value(true))
                .andExpect(jsonPath("$.items[1].aiPending").value(false));

        when(claude.configured()).thenReturn(false);
        mvc.perform(get("/api/feed?include=NEWS")).andExpect(jsonPath("$.items[0].aiPending").value(false));

        when(claude.configured()).thenReturn(true);
        reply("""
                {"articles":[{"id":"A1","relevance":"MAIN","story":"A1"}]}""");
        sweeper.sweep();
        mvc.perform(get("/api/feed?include=NEWS")).andExpect(jsonPath("$.items[0].aiPending").value(false));
    }

    @Test
    void retriesBadRepliesThreeTimesThenGivesUp() {
        article(1, SALE, 1);
        reply("not json");

        for (int i = 0; i < 5; i++) {
            sweeper.sweep();
        }

        verify(claude, times(3)).completeJson(anyString(), anyString(), anyInt(), anyMap());
        assertThat(judgement(1)).containsEntry("ai_relevance", null).containsEntry("triage_attempts", 3);
    }

    @Test
    void stopsAtTheDailyTokenCap() {
        jdbc.update("insert into triage_call (called_at, articles, input_tokens, prompt_version)"
                + " values (?, 1, 600000, 1)", Timestamp.from(NOW.minusSeconds(60)));
        article(1, SALE, 1);

        sweeper.sweep();

        verify(claude, never()).completeJson(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void pausesWhenOutOfCreditWithoutCountingAnAttempt() {
        article(1, SALE, 1);
        when(claude.completeJson(anyString(), anyString(), anyInt(), anyMap()))
                .thenThrow(new ClaudeClient.NoCreditException(new RuntimeException()));

        sweeper.sweep();
        sweeper.sweep();

        verify(claude, times(1)).completeJson(anyString(), anyString(), anyInt(), anyMap());
        assertThat(judgement(1)).containsEntry("triage_attempts", 0);
        assertThat(sweeper.pausedUntil()).isEqualTo(Instant.parse("2026-12-16T00:00:00Z"));
    }

    @Test
    void doesNothingWithoutAKey() {
        when(claude.configured()).thenReturn(false);
        article(1, SALE, 1);

        sweeper.sweep();

        verify(claude, never()).completeJson(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void sendsLargeQueuesInBatches() {
        for (int i = 1; i <= 25; i++) {
            article(i, "Headline number " + i + " about Vodafone today", 1);
        }
        List<String> answers = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            answers.add("{\"id\":\"A" + i + "\",\"relevance\":\"MAIN\",\"story\":\"A" + i + "\"}");
        }
        reply("{\"articles\":[" + String.join(",", answers) + "]}");

        sweeper.sweep();

        verify(claude, times(2)).completeJson(anyString(), anyString(), anyInt(), anyMap());
        assertThat(jdbc.queryForObject("select count(*) from article_company where ai_relevance is not null",
                Integer.class)).isEqualTo(25);
    }

    private void reply(String json) {
        when(claude.completeJson(anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(new ClaudeClient.Reply(json, 1000, 50, "claude-haiku-5-5", ClaudeClient.Stop.COMPLETE));
    }

    private void article(long id, String title, int hoursAgo) {
        article(id, title, hoursAgo, 0.9f);
    }

    private void article(long id, String title, int hoursAgo, float match) {
        jdbc.update("""
                insert into article (id, provider, url, url_hash, title, title_norm_hash, publisher, published_at)
                values (?, 'test', ?, ?, ?, ?, 'Test News', ?)
                """, id, "https://x/" + id, "u" + id, title, "t" + id,
                Timestamp.from(NOW.minus(Duration.ofHours(hoursAgo))));
        jdbc.update("insert into article_company (article_id, company_id, match_type, relevance)"
                + " values (?, ?, 'KEYWORD', ?)", id, vod, match);
    }

    private Map<String, Object> judgement(long article) {
        return jdbc.queryForMap("select ac.ai_relevance, ac.triage_attempts, a.story_id from article_company ac"
                + " join article a on a.id = ac.article_id where a.id = ?", article);
    }
}
