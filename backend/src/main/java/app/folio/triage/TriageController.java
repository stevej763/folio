package app.folio.triage;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.folio.ai.AiSettings;
import app.folio.config.AppProperties;
import app.folio.summary.ClaudeClient;

/** What the Status page shows about news triage. */
@RestController
@RequestMapping("/api/admin/triage")
public class TriageController {

    /** Claude Haiku 5.5 list prices, US dollars per million tokens (prompts up to 100K). */
    private static final double INPUT_PRICE = 0.10;
    private static final double OUTPUT_PRICE = 0.50;

    private final TriageStore store;
    private final TriageSweeper sweeper;
    private final ClaudeClient claude;
    private final AppProperties.Claude config;
    private final AiSettings settings;

    TriageController(TriageStore store, TriageSweeper sweeper, ClaudeClient claude, AppProperties props,
            AiSettings settings) {
        this.store = store;
        this.sweeper = sweeper;
        this.claude = claude;
        this.config = props.claude();
        this.settings = settings;
    }

    public record Today(int calls, int articles, long inputTokens, long outputTokens, long tokenCap,
                        double estimatedCostUsd) {
    }

    public record Status(boolean enabled, boolean configured, String model, int pending, String lastError,
                         Instant pausedUntil, Today today) {
    }

    @GetMapping
    public Status status() {
        TriageStore.Usage used = store.usageSince(sweeper.startOfToday());
        double cost = (used.inputTokens() * INPUT_PRICE + used.outputTokens() * OUTPUT_PRICE) / 1_000_000;
        return new Status(settings.get().newsTriage(), claude.configured(), config.model(),
                store.pendingCount(sweeper.oldest()), store.lastError(), sweeper.pausedUntil(),
                new Today(used.calls(), used.articles(), used.inputTokens(), used.outputTokens(),
                        config.triage().dailyTokenCap(), cost));
    }
}
