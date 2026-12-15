package app.folio.summary;

import java.util.Locale;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/** AI filing summary metrics: what happened to each filing, what it cost in tokens, and what is waiting. */
@Component
class SummaryMetrics {

    private final MeterRegistry registry;
    private final SummaryJobs jobs;

    SummaryMetrics(MeterRegistry registry, SummaryJobs jobs) {
        this.registry = registry;
        this.jobs = jobs;
        job("done", 0);
        job("skipped", 0);
        job("failed", 0);
    }

    /** The gauges, read when scraped. */
    void register(String model, long dailyTokenCap, Supplier<SummaryJobs.Usage> today, Supplier<Boolean> paused) {
        tokens(model, "input", 0);
        tokens(model, "output", 0);
        gauge("folio.summary.queue", "Filings by the state of their summary job", "status", "pending",
                () -> jobs.counts().pending());
        gauge("folio.summary.queue", "Filings by the state of their summary job", "status", "failed",
                () -> jobs.counts().failed());
        Gauge.builder("folio.claude.tokens.today", today, s -> s.get().inputTokens() + s.get().outputTokens())
                .description("Tokens used since midnight London time, which the daily cap limits")
                .strongReference(true).register(registry);
        Gauge.builder("folio.claude.tokens.daily.cap", () -> dailyTokenCap).register(registry);
        Gauge.builder("folio.summary.paused", paused, s -> s.get() ? 1 : 0)
                .description("1 while summaries wait because the Claude account is out of credit")
                .strongReference(true).register(registry);
    }

    Timer.Sample start() {
        return Timer.start(registry);
    }

    void request(Timer.Sample sample, boolean succeeded) {
        sample.stop(Timer.builder("folio.claude.request")
                .description("Requests to the Claude API")
                .tag("outcome", succeeded ? "success" : "error")
                .register(registry));
    }

    void tokens(ClaudeClient.Reply reply) {
        tokens(reply.model(), "input", reply.inputTokens());
        tokens(reply.model(), "output", reply.outputTokens());
    }

    /** @param outcome done, skipped or failed */
    void job(String outcome) {
        job(outcome.toLowerCase(Locale.ROOT), 1);
    }

    private void job(String outcome, int count) {
        registry.counter("folio.summary.jobs", "outcome", outcome).increment(count);
    }

    private void tokens(String model, String direction, long count) {
        registry.counter("folio.claude.tokens", "model", model, "direction", direction).increment(count);
    }

    private void gauge(String name, String description, String tag, String value, Supplier<Number> read) {
        Gauge.builder(name, read, s -> s.get().doubleValue())
                .description(description).tag(tag, value).strongReference(true).register(registry);
    }
}
