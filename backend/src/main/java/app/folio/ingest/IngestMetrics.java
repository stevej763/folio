package app.folio.ingest;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Ingest metrics, labelled by provider. Publishers are not a label: the news search feeds bring an
 * unbounded number of them.
 */
@Component
class IngestMetrics {

    enum Outcome {
        SUCCESS, ERROR, RATE_LIMITED
    }

    private final MeterRegistry registry;
    private final ProviderCursorRepository cursors;
    /** Epoch seconds of each provider's latest successful fetch. */
    private final Map<String, AtomicLong> lastSuccess = new ConcurrentHashMap<>();

    IngestMetrics(MeterRegistry registry, ProviderCursorRepository cursors) {
        this.registry = registry;
        this.cursors = cursors;
    }

    /** Creates the provider's series at zero, so rates and increases work from the first scrape. */
    void register(String provider, IngestService.Kind kind, BooleanSupplier enabled, BooleanSupplier paused) {
        for (Outcome outcome : Outcome.values()) {
            fetchTimer(provider, outcome);
        }
        if (kind == IngestService.Kind.FILINGS) {
            filings(provider, "created", 0);
            filings(provider, "duplicate", 0);
        } else {
            articles(provider, "created", 0);
            articles(provider, "duplicate", 0);
            articles(provider, "irrelevant", 0);
            articles(provider, "blocked", 0);
        }
        Gauge.builder("folio.ingest.provider.enabled", enabled, s -> s.getAsBoolean() ? 1 : 0)
                .description("1 if the provider is configured to run")
                .tag("provider", provider).strongReference(true).register(registry);
        Gauge.builder("folio.ingest.provider.paused", paused, s -> s.getAsBoolean() ? 1 : 0)
                .description("1 while the provider is left alone after being rate limited")
                .tag("provider", provider).strongReference(true).register(registry);
        // Seeded from the cursors so a restart doesn't hide how long a provider has been failing.
        cursors.findLastSuccessAt(provider).ifPresent(at -> succeeded(provider, at));
    }

    void fetch(String provider, Outcome outcome, Timer.Sample sample) {
        sample.stop(fetchTimer(provider, outcome));
        if (outcome == Outcome.SUCCESS) {
            succeeded(provider, Instant.now());
        }
    }

    Timer.Sample start() {
        return Timer.start(registry);
    }

    /** Adds one run's results. */
    void run(IngestService.Kind kind, IngestService.RunSummary run) {
        if (kind == IngestService.Kind.FILINGS) {
            filings(run.provider(), "created", run.created());
            filings(run.provider(), "duplicate", run.duplicates());
        } else {
            articles(run.provider(), "created", run.created());
            articles(run.provider(), "duplicate", run.duplicates());
            articles(run.provider(), "irrelevant", run.irrelevant());
            articles(run.provider(), "blocked", run.blocked());
        }
    }

    private Timer fetchTimer(String provider, Outcome outcome) {
        return Timer.builder("folio.ingest.fetch")
                .description("Fetches from a provider: one per company, or one per feed run")
                .tag("provider", provider)
                .tag("outcome", outcome.name().toLowerCase(java.util.Locale.ROOT))
                .register(registry);
    }

    private void articles(String provider, String outcome, int count) {
        registry.counter("folio.ingest.articles", "provider", provider, "outcome", outcome).increment(count);
    }

    private void filings(String provider, String outcome, int count) {
        registry.counter("folio.ingest.filings", "provider", provider, "outcome", outcome).increment(count);
    }

    private void succeeded(String provider, Instant at) {
        lastSuccess.computeIfAbsent(provider, name -> {
            AtomicLong seconds = new AtomicLong();
            Gauge.builder("folio.ingest.last.success", seconds, AtomicLong::get)
                    .description("When the provider last fetched successfully, in epoch seconds")
                    .baseUnit("seconds").tag("provider", name).strongReference(true).register(registry);
            return seconds;
        }).set(at.getEpochSecond());
    }
}
