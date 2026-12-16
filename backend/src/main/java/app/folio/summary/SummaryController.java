package app.folio.summary;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.folio.ai.AiSettings;
import app.folio.config.AppProperties;

/** What the Status page shows about filing summaries. */
@RestController
@RequestMapping("/api/admin/summaries")
public class SummaryController {

    /** Claude Haiku 5.5 list prices, US dollars per million tokens (prompts up to 100K). */
    private static final double INPUT_PRICE = 0.10;
    private static final double OUTPUT_PRICE = 0.50;

    private final SummaryJobs jobs;
    private final SummarySweeper sweeper;
    private final ClaudeClient claude;
    private final AppProperties.Claude config;
    private final AiSettings settings;

    public SummaryController(SummaryJobs jobs, SummarySweeper sweeper, ClaudeClient claude, AppProperties props,
            AiSettings settings) {
        this.jobs = jobs;
        this.sweeper = sweeper;
        this.claude = claude;
        this.config = props.claude();
        this.settings = settings;
    }

    public record Today(int filings, int filingCap, long inputTokens, long outputTokens, long tokenCap,
                        double estimatedCostUsd) {
    }

    public record Status(boolean enabled, boolean configured, String model, int pending, int done, int skipped,
                         int failed, String lastError, Instant pausedUntil, Today today) {
    }

    @GetMapping
    public Status status() {
        SummaryJobs.Counts counts = jobs.counts();
        SummaryJobs.Usage used = jobs.usageSince(sweeper.startOfToday());
        double cost = (used.inputTokens() * INPUT_PRICE + used.outputTokens() * OUTPUT_PRICE) / 1_000_000;
        return new Status(settings.get().filingSummaries(), claude.configured(), config.model(), counts.pending(), counts.done(),
                counts.skipped(), counts.failed(), jobs.lastError(), sweeper.pausedUntil(),
                new Today(used.items(), config.dailyItemCap(), used.inputTokens(), used.outputTokens(),
                        config.dailyTokenCap(), cost));
    }
}
