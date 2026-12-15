package app.folio.trading212;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/** Trading 212 sync outcomes, for holdings and each kind of history. */
@Component
class Trading212Metrics {

    enum Outcome {
        SUCCESS, PARTIAL, FAILED
    }

    private final MeterRegistry registry;
    private final Map<String, AtomicLong> lastSuccess = new ConcurrentHashMap<>();

    Trading212Metrics(MeterRegistry registry) {
        this.registry = registry;
        for (String type : new String[] {"holdings", "orders", "dividends", "transactions"}) {
            for (Outcome outcome : Outcome.values()) {
                // Only holdings are synced for all accounts at once, so only they can be partly successful.
                if (outcome != Outcome.PARTIAL || type.equals("holdings")) {
                    syncs(type, outcome, 0);
                }
            }
        }
    }

    void sync(String type, Outcome outcome) {
        syncs(type, outcome, 1);
        if (outcome == Outcome.SUCCESS) {
            lastSuccess.computeIfAbsent(type, name -> {
                AtomicLong seconds = new AtomicLong();
                Gauge.builder("folio.trading212.sync.last.success", seconds, AtomicLong::get)
                        .description("When this last synced successfully, in epoch seconds")
                        .baseUnit("seconds").tag("type", name).strongReference(true).register(registry);
                return seconds;
            }).set(Instant.now().getEpochSecond());
        }
    }

    private void syncs(String type, Outcome outcome, int count) {
        registry.counter("folio.trading212.sync", "type", type, "outcome", outcome.name().toLowerCase(Locale.ROOT))
                .increment(count);
    }
}
