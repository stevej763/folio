package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import app.folio.IntegrationTest;
import app.folio.summary.ClaudeClient;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.json.JsonMapper;

class WhatHappenedServiceTest extends IntegrationTest {

    private static final LocalDate MONDAY = LocalDate.parse("2026-12-14");
    private static final LocalDate TUESDAY = LocalDate.parse("2026-12-15");
    private static final String NOON = "2026-12-14T12:00:00Z";

    @Autowired
    WhatHappenedService service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MeterRegistry registry;

    private long vod;

    @BeforeEach
    void seed() {
        service.use(Clock.fixed(Instant.parse("2026-12-15T07:30:00Z"), ZoneOffset.UTC));
        when(claude.configured()).thenReturn(true);
        reply(json("Vodafone reported."), ClaudeClient.Stop.COMPLETE);
        vod = company("Vodafone", "OWNED");
    }

    @AfterEach
    void cleanUp() {
        service.use(Clock.systemUTC());
        jdbc.execute("TRUNCATE claude_exchange");
        jdbc.execute("TRUNCATE filing, article_company, article, watchlist_item, company CASCADE");
        jdbc.update("delete from blocked_publisher where name_key = 'spam'");
    }

    @Test
    void sendsFilingSummariesAndHeadlinesForHoldings() {
        filing(vod, "Trading Update", "Q3 update", "Revenue rose.", NOON, false);
        filing(vod, "Results", "Half year results", null, "2026-12-15T07:00:00Z", false);
        article(vod, "Vodafone wins a contract", "MAIN", 0.9, null, NOON);
        long watched = company("Tesco", "WATCHING");
        article(watched, "Tesco opens shops", "MAIN", 0.9, null, NOON);
        filing(watched, "Results", "Tesco results", null, NOON, false);

        assertThat(paragraph()).contains("Vodafone reported.");

        assertThat(prompt()).containsSubsequence(
                "- Vodafone, filing on 15 December: Results: Half year results",
                "- Vodafone, filing on 14 December: Revenue rose.",
                "- Vodafone, headline on 14 December: Vodafone wins a contract")
                .doesNotContain("Tesco");
    }

    @Test
    void leavesOutWhatIsOutsideTheDatesOrNotWorthTelling() {
        article(vod, "Too early", "MAIN", 0.9, null, "2026-12-13T23:59:00Z");
        article(vod, "After now", "MAIN", 0.9, null, "2026-12-15T08:00:00Z");
        filing(vod, "Holding(s)", "Routine", null, NOON, true);
        article(vod, "Passing mention", "MENTION", 0.9, null, NOON);
        article(vod, "Unrelated", "UNRELATED", 0.9, null, NOON);
        article(vod, "Weak and unjudged", null, 0.3, null, NOON);
        article(vod, "Strong and unjudged", null, 0.6, null, NOON);
        article(vod, "Affects it", "AFFECTS", 0.4, null, NOON);
        article(vod, "Blocked", "MAIN", 0.9, null, NOON);
        jdbc.update("update article set publisher = 'Spam' where title = 'Blocked'");
        jdbc.update("insert into blocked_publisher (name, name_key) values ('Spam', 'spam')");

        paragraph();

        assertThat(prompt()).contains("Strong and unjudged", "Affects it")
                .doesNotContain("Too early", "After now", "Routine", "Passing mention", "Unrelated", "Weak and",
                        "Blocked");
    }

    @Test
    void sendsEachStoryOnce() {
        long first = article(vod, "Vodafone buys a firm", "MAIN", 0.9, null, NOON);
        jdbc.update("update article set story_id = id where id = ?", first);
        article(vod, "Vodafone to acquire firm", "MAIN", 0.9, first, "2026-12-14T13:00:00Z");

        paragraph();

        assertThat(prompt()).contains("Vodafone buys a firm").doesNotContain("to acquire");
    }

    @Test
    void capsTheItemsForOneCompany() {
        for (int i = 0; i < WhatHappenedService.MAX_PER_COMPANY + 3; i++) {
            article(vod, "Headline " + i, "MAIN", 0.9, null, NOON);
        }

        paragraph();

        assertThat(prompt().lines()).hasSize(WhatHappenedService.MAX_PER_COMPANY);
    }

    @Test
    void asksNothingWithoutNewsOrAKey() {
        assertThat(paragraph()).contains(EmailFormat.NOTHING_HAPPENED);
        article(vod, "News", "MAIN", 0.9, null, NOON);
        when(claude.configured()).thenReturn(false);
        assertThat(paragraph()).isEmpty();

        verify(claude, never()).completeJson(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void keepsThePromptAndReplyEvenWhenItIsCutOff() {
        article(vod, "News", "MAIN", 0.9, null, NOON);
        reply("{\"overview\": \"Cut o", ClaudeClient.Stop.MAX_TOKENS);

        assertThat(paragraph()).contains(EmailFormat.SUMMARY_FAILED);

        Map<String, Object> row = jdbc.queryForMap("select * from claude_exchange");
        assertThat(row).containsEntry("purpose", "what-happened")
                .containsEntry("response", "{\"overview\": \"Cut o")
                .containsEntry("stop_reason", "MAX_TOKENS")
                .containsEntry("max_tokens", WhatHappenedService.MAX_REPLY_TOKENS)
                .containsEntry("output_tokens", 80L);
        assertThat((String) row.get("user_prompt")).contains("Vodafone");
        assertThat((String) row.get("system_prompt")).isNotBlank();
    }

    @Test
    void asksOnceForTheSameItems() {
        article(vod, "News", "MAIN", 0.9, null, NOON);

        paragraph();
        paragraph();
        verify(claude, times(1)).completeJson(anyString(), anyString(), anyInt(), anyMap());

        article(vod, "More news", "MAIN", 0.9, null, NOON);
        paragraph();
        verify(claude, times(2)).completeJson(anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void saysSoWhenClaudeCannotWriteIt() {
        article(vod, "News", "MAIN", 0.9, null, NOON);
        when(claude.completeJson(anyString(), anyString(), anyInt(), anyMap())).thenThrow(new IllegalStateException("overloaded"));
        assertThat(paragraph()).contains(EmailFormat.SUMMARY_FAILED);

        // A failure isn't remembered, so the next send asks again.
        reply("Cut off", ClaudeClient.Stop.MAX_TOKENS);
        assertThat(paragraph()).contains(EmailFormat.SUMMARY_FAILED);

        service.use(Clock.fixed(Instant.parse("2026-12-15T07:30:00Z"), ZoneOffset.UTC));
        reply(json(""), ClaudeClient.Stop.COMPLETE);
        assertThat(paragraph()).contains(EmailFormat.NOTHING_HAPPENED);
    }

    @Test
    void tellsClaudeThePeriodAndWritesALineForEachCompany() {
        article(vod, "News", "MAIN", 0.9, null, NOON);
        reply(json("This week: a quiet one.", "Vodafone", "Reported.\nRevenue rose.", "BP", "Cut its buyback."),
                ClaudeClient.Stop.COMPLETE);

        assertThat(service.paragraph(EmailKind.WEEKLY, MONDAY, TUESDAY))
                .contains("This week, a quiet one.\nVodafone: Reported. Revenue rose.\nBP: Cut its buyback.");

        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        verify(claude).completeJson(system.capture(), anyString(), anyInt(), anyMap());
        assertThat(system.getValue()).contains("the weekly email, covering 14 December 2026 to 15 December 2026");
    }

    @Test
    void countsEachParagraphAndRequestByOutcome() {
        double written = paragraphs("written");
        double nothing = paragraphs("nothing");
        double failed = paragraphs("failed");
        long succeeded = requests("success");
        long errored = requests("error");

        paragraph();
        article(vod, "News", "MAIN", 0.9, null, NOON);
        when(claude.completeJson(anyString(), anyString(), anyInt(), anyMap())).thenThrow(new IllegalStateException("overloaded"));
        paragraph();
        reply("Cut off", ClaudeClient.Stop.MAX_TOKENS);
        paragraph();
        article(vod, "More news", "MAIN", 0.9, null, NOON);
        reply(json("Vodafone reported."), ClaudeClient.Stop.COMPLETE);
        paragraph();
        paragraph();

        assertThat(paragraphs("nothing") - nothing).isEqualTo(1);
        assertThat(paragraphs("failed") - failed).isEqualTo(2);
        assertThat(paragraphs("written") - written).isEqualTo(1);
        assertThat(requests("error") - errored).isEqualTo(1);
        assertThat(requests("success") - succeeded).isEqualTo(2);
    }

    private double paragraphs(String outcome) {
        return registry.get("folio.email.what.happened").tags("kind", "daily", "outcome", outcome).counter().count();
    }

    private long requests(String outcome) {
        return registry.get("folio.claude.request").tag("outcome", outcome).timer().count();
    }

    private Optional<String> paragraph() {
        return service.paragraph(EmailKind.DAILY, MONDAY, TUESDAY);
    }

    private String prompt() {
        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(claude).completeJson(anyString(), user.capture(), anyInt(), anyMap());
        return user.getValue();
    }

    private void reply(String text, ClaudeClient.Stop stop) {
        org.mockito.Mockito.doReturn(new ClaudeClient.Reply(text, 500, 80, "claude-haiku-5-5", stop))
                .when(claude).completeJson(anyString(), anyString(), anyInt(), anyMap());
    }

    /** A reply in the prompt's shape; {@code companies} alternates names and news. */
    private static String json(String overview, String... companies) {
        List<Map<String, String>> entries = new ArrayList<>();
        for (int i = 0; i < companies.length; i += 2) {
            entries.add(Map.of("name", companies[i], "news", companies[i + 1]));
        }
        return JsonMapper.shared().writeValueAsString(Map.of("overview", overview, "companies", entries));
    }

    private long company(String name, String status) {
        long id = jdbc.queryForObject("""
                insert into company (symbol, base_symbol, name, market, country, currency)
                values (?, ?, ?, 'UK', 'GB', 'GBX') returning id""", Long.class, name.toUpperCase() + ".L",
                name.toUpperCase(), name);
        jdbc.update("insert into watchlist_item (company_id, status) values (?, ?)", id, status);
        return id;
    }

    private void filing(long company, String type, String title, String summary, String at, boolean noisy) {
        jdbc.update("""
                insert into filing (company_id, source, external_id, type, title, url, filed_at, noisy, summary)
                values (?, 'FCA_NSM', ?, ?, ?, 'https://example.test', ?, ?, ?)""",
                company, title + at, type, title, Timestamp.from(Instant.parse(at)), noisy, summary);
    }

    private long article(long company, String title, String ai, double match, Long story, String at) {
        long id = jdbc.queryForObject("""
                insert into article (provider, url, url_hash, title, title_norm_hash, published_at, fetched_at, story_id)
                values ('test', 'https://example.test', md5(?), ?, md5(?), ?, now(), ?) returning id""", Long.class,
                title, title, title, Timestamp.from(Instant.parse(at)), story);
        jdbc.update("""
                insert into article_company (article_id, company_id, match_type, relevance, ai_relevance)
                values (?, ?, 'KEYWORD', ?, ?)""", id, company, match, ai);
        return id;
    }
}
