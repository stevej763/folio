package app.folio.triage;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import app.folio.summary.ClaudeClient;

/** News triage metrics. Requests and tokens share the Claude meters with filing summaries. */
@Component
class TriageMetrics {

    private final MeterRegistry registry;

    TriageMetrics(MeterRegistry registry) {
        this.registry = registry;
        articles("judged", 0);
        articles("matched", 0);
        articles("failed", 0);
    }

    /** The gauges, read when scraped. */
    void register(long dailyTokenCap, Supplier<Number> queued, Supplier<Number> tokensToday,
                  Supplier<Boolean> paused) {
        gauge("folio.triage.queue", "Article and company links waiting to be judged", queued);
        gauge("folio.triage.tokens.today", "Tokens used since midnight London time", tokensToday);
        gauge("folio.triage.paused", "1 while triage waits because the Claude account is out of credit",
                () -> paused.get() ? 1 : 0);
        Gauge.builder("folio.triage.tokens.daily.cap", () -> dailyTokenCap).register(registry);
    }

    /** @param outcome judged (by the model), matched (by headline, free) or failed */
    void articles(String outcome, int count) {
        registry.counter("folio.triage.articles", "outcome", outcome).increment(count);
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
        registry.counter("folio.claude.tokens", "model", reply.model(), "direction", "input")
                .increment(reply.inputTokens());
        registry.counter("folio.claude.tokens", "model", reply.model(), "direction", "output")
                .increment(reply.outputTokens());
    }

    private void gauge(String name, String description, Supplier<Number> read) {
        Gauge.builder(name, read, s -> s.get().doubleValue())
                .description(description).strongReference(true).register(registry);
    }
}
