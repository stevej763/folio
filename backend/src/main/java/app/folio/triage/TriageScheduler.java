package app.folio.triage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sweeps on a timer rather than as articles arrive, so they collect into fewer, cheaper requests.
 */
@Component
@ConditionalOnProperty(name = "app.claude.triage.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class TriageScheduler {

    private final TriageSweeper sweeper;

    public TriageScheduler(TriageSweeper sweeper) {
        this.sweeper = sweeper;
    }

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "${app.claude.triage.interval:PT10M}")
    public void tick() {
        sweeper.sweep();
    }
}
