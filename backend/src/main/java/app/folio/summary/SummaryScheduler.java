package app.folio.summary;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Retries failures and picks up anything the ingest nudge missed. */
@Component
@ConditionalOnProperty(name = "app.claude.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class SummaryScheduler {

    private final SummarySweeper sweeper;

    public SummaryScheduler(SummarySweeper sweeper) {
        this.sweeper = sweeper;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT10M")
    public void tick() {
        sweeper.sweep();
    }
}
