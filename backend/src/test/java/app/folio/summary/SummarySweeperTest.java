package app.folio.summary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static app.folio.TestCsrf.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;
import app.folio.filing.Filing;
import app.folio.ingest.FilingStore;
import io.micrometer.core.instrument.MeterRegistry;

@WithMockUser
class SummarySweeperTest extends IntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T09:00:00Z");

    @Autowired
    SummarySweeper sweeper;

    @Autowired
    FilingStore store;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Autowired
    MeterRegistry registry;

    @Autowired
    @Qualifier("applicationTaskExecutor")
    TaskExecutor executor;

    /** Nudges are recorded, not run, so each test decides when the sweep happens. */
    private final List<Runnable> nudges = new ArrayList<>();
    private long vod;

    @BeforeEach
    void seed() {
        at(NOW);
        when(claude.configured()).thenReturn(true);
        jdbc.update("update ai_settings set filing_summaries = true");
        when(fcaNsm.artefact(anyString())).thenReturn(
                ("<p>" + "Revenue rose by ten per cent. ".repeat(600) + "</p>").getBytes(StandardCharsets.UTF_8));
        reply("Revenue rose.");
        vod = company("VOD.L", "OWNED");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("update ai_settings set filing_summaries = false");
        sweeper.use((Executor) executor, Clock.systemUTC());
        jdbc.execute("TRUNCATE filing_summary_job, filing, watchlist_item, company CASCADE");
    }

    private void at(Instant now) {
        sweeper.use(nudges::add, Clock.fixed(now, ZoneOffset.UTC));
    }

    private void reply(String text) {
        when(claude.complete(anyString(), anyString()))
                .thenReturn(new ClaudeClient.Reply(text, 1000, 50, "claude-haiku-5-5", ClaudeClient.Stop.COMPLETE));
    }

    private long company(String symbol, String status) {
        long id = jdbc.queryForObject("insert into company (symbol, base_symbol, market, country, currency, name)"
                + " values (?, ?, 'UK', 'GB', 'GBX', ?) returning id", Long.class, symbol, symbol, symbol + " plc");
        if (status != null) {
            jdbc.update("insert into watchlist_item (company_id, status) values (?, ?)", id, status);
        }
        return id;
    }

    private static Filing filing(long company, Filing.Source source, String id, String type, boolean noisy,
                                 Duration age) {
        return new Filing(company, source, id, type, null, type + " " + id,
                "https://fca.test/artefacts/" + id + ".html", NOW.minus(age), noisy);
    }

    private void ingest(Filing... filings) {
        store.store(List.of(filings));
    }

    private Filing results(String id) {
        return filing(vod, Filing.Source.FCA_NSM, id, "Half-year Report", false, Duration.ofHours(1));
    }

    private Map<String, Object> job(String externalId) {
        return jdbc.queryForMap("select j.*, f.summary, f.summary_model, f.summary_prompt_version"
                + " from filing_summary_job j join filing f on f.id = j.filing_id where f.external_id = ?", externalId);
    }

    @Test
    void queuesOnlyRecentEligibleRnsFilings() {
        long other = company("GONE.L", null);
        ingest(results("wanted"),
                filing(vod, Filing.Source.FCA_NSM, "routine", "Transaction in Own Shares", true, Duration.ZERO),
                filing(vod, Filing.Source.FCA_NSM, "proxy", "Proxy Form", false, Duration.ZERO),
                filing(vod, Filing.Source.FCA_NSM, "old", "Half-year Report", false, Duration.ofDays(8)),
                filing(vod, Filing.Source.COMPANIES_HOUSE, "ch", "AA", false, Duration.ZERO),
                filing(other, Filing.Source.FCA_NSM, "unwatched", "Half-year Report", false, Duration.ZERO));

        assertThat(jdbc.queryForList("select f.external_id from filing_summary_job j"
                + " join filing f on f.id = j.filing_id", String.class)).containsExactly("wanted");
        assertThat(nudges).hasSize(1);
        verify(fcaNsm, never()).artefact(anyString());
    }

    @Test
    void storesTheSummaryAndUsageOnceAndServesItInTheFeed() throws Exception {
        ingest(results("a"));

        sweeper.sweep();
        sweeper.sweep();

        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(claude, times(1)).complete(anyString(), sent.capture());
        assertThat(sent.getValue()).startsWith("Company: VOD.L plc\nFiling type: Half-year Report\nTitle: ")
                .hasSizeLessThan(12_200);
        assertThat(job("a")).containsEntry("status", "DONE").containsEntry("attempts", 1)
                .containsEntry("input_tokens", 1000L).containsEntry("output_tokens", 50L)
                .containsEntry("summary", "Revenue rose.").containsEntry("summary_model", "claude-haiku-5-5")
                .containsEntry("summary_prompt_version", 1);
        mvc.perform(get("/api/feed")).andExpect(jsonPath("$.items[0].aiSummary").value("Revenue rose."));
        mvc.perform(get("/api/admin/summaries")).andExpect(status().isOk())
                .andExpect(jsonPath("$.done").value(1))
                .andExpect(jsonPath("$.today.filings").value(1))
                .andExpect(jsonPath("$.today.estimatedCostUsd").value(0.000125));
    }

    /** The registry is shared by every test, so these compare before and after. */
    @Test
    void countsJobsRequestsAndTokens() {
        double done = jobs("done");
        double input = tokens("input");
        long requests = registry.find("folio.claude.request").tag("outcome", "success").timers().stream()
                .mapToLong(t -> t.count()).sum();
        ingest(results("a"));

        sweeper.sweep();

        assertThat(jobs("done") - done).isEqualTo(1);
        assertThat(tokens("input") - input).isEqualTo(1000);
        assertThat(registry.get("folio.claude.request").tag("outcome", "success").timer().count() - requests)
                .isEqualTo(1);
        assertThat(registry.get("folio.claude.tokens.today").gauge().value()).isEqualTo(1050);
        assertThat(registry.get("folio.summary.queue").tag("status", "pending").gauge().value()).isZero();
    }

    private double jobs(String outcome) {
        return registry.get("folio.summary.jobs").tag("outcome", outcome).counter().count();
    }

    private double tokens(String direction) {
        return registry.get("folio.claude.tokens").tags("model", "claude-haiku-5-5", "direction", direction)
                .counter().count();
    }

    @Test
    void showsNothingWhenTheModelSaysThereIsNotEnough() throws Exception {
        reply("INSUFFICIENT");
        ingest(results("a"));

        sweeper.sweep();

        assertThat(job("a")).containsEntry("status", "SKIPPED").containsEntry("summary", null);
        mvc.perform(get("/api/feed")).andExpect(jsonPath("$.items[0].aiSummary").isEmpty());
    }

    @Test
    void leavesIngestAndTheFeedAloneWithoutAKey() throws Exception {
        when(claude.configured()).thenReturn(false);
        ingest(results("a"));

        sweeper.sweep();

        assertThat(nudges).isEmpty();
        assertThat(job("a")).containsEntry("status", "PENDING");
        verify(claude, never()).complete(any(), any());
        mvc.perform(get("/api/feed")).andExpect(jsonPath("$.items[0].title").value("Half-year Report a"));
    }

    @Test
    void sendsNothingWhileSwitchedOffAndStartsWhenSwitchedOn() throws Exception {
        jdbc.update("update ai_settings set filing_summaries = false");
        ingest(results("a"));
        sweeper.sweep();
        assertThat(nudges).isEmpty();
        verify(claude, never()).complete(anyString(), anyString());

        mvc.perform(put("/api/settings/ai").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filingSummaries\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filingSummaries").value(true))
                .andExpect(jsonPath("$.newsTriage").value(false))
                .andExpect(jsonPath("$.available").value(true));
        assertThat(nudges).hasSize(1);
        nudges.getFirst().run();

        assertThat(job("a")).containsEntry("status", "DONE");
    }

    @Test
    void retriesAFailureThreeTimesAtMost() {
        when(fcaNsm.artefact(anyString())).thenThrow(new IllegalStateException("503 from the FCA"));
        ingest(results("a"));

        for (int i = 0; i < 5; i++) {
            sweeper.sweep();
        }

        assertThat(job("a")).containsEntry("status", "FAILED").containsEntry("attempts", 3)
                .containsEntry("last_error", "IllegalStateException: 503 from the FCA");
        verify(fcaNsm, times(3)).artefact(anyString());
    }

    @Test
    void stopsAtTheDailyCapUntilTheNextDay() {
        ingest(results("spent"), results("waiting"));
        jdbc.update("update filing_summary_job set status = 'DONE', input_tokens = 500000, updated_at = ?"
                + " where filing_id = (select id from filing where external_id = 'spent')", Timestamp.from(NOW));

        sweeper.sweep();
        verify(claude, never()).complete(any(), any());
        assertThat(job("waiting")).containsEntry("status", "PENDING");

        at(NOW.plus(Duration.ofDays(1)));
        sweeper.sweep();
        assertThat(job("waiting")).containsEntry("status", "DONE");
    }

    @Test
    void pausesUntilTomorrowWhenOutOfCredit() throws Exception {
        when(claude.complete(anyString(), anyString()))
                .thenThrow(new ClaudeClient.NoCreditException(new RuntimeException()));
        ingest(results("a"));

        sweeper.sweep();
        sweeper.sweep();

        verify(claude, times(1)).complete(anyString(), anyString());
        assertThat(job("a")).containsEntry("status", "PENDING").containsEntry("attempts", 0);
        mvc.perform(get("/api/admin/summaries"))
                .andExpect(jsonPath("$.pausedUntil").value("2026-12-16T00:00:00Z"));
    }
}
