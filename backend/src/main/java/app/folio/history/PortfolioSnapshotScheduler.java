package app.folio.history;

import java.time.LocalTime;
import java.time.ZonedDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Takes the nightly portfolio snapshot just after midnight London time, dated the day before (the day
 * whose closing prices it holds). If the app was down at midnight and starts before the London open, it
 * catches up; later than that the prices have moved on, so the day is left as a gap.
 * Off with app.ingest.enabled=false.
 */
@Component
@ConditionalOnProperty(name = "app.ingest.enabled", havingValue = "true")
public class PortfolioSnapshotScheduler {

    private static final Logger log = LoggerFactory.getLogger(PortfolioSnapshotScheduler.class);
    private static final LocalTime CATCH_UP_UNTIL = LocalTime.of(8, 0);

    private final PortfolioSnapshotService snapshots;
    private final TaskExecutor executor;

    public PortfolioSnapshotScheduler(PortfolioSnapshotService snapshots,
                                      @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.snapshots = snapshots;
        this.executor = executor;
    }

    @Scheduled(cron = "${app.history.snapshot-cron:0 5 0 * * *}", zone = "Europe/London")
    public void nightly() {
        if (snapshots.isConfigured()) {
            snapshots.snapshot(snapshots.today().minusDays(1));
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUp() {
        if (!snapshots.isConfigured()) {
            return;
        }
        ZonedDateTime now = ZonedDateTime.now(PortfolioSnapshotService.LONDON);
        var yesterday = now.toLocalDate().minusDays(1);
        if (now.toLocalTime().isBefore(CATCH_UP_UNTIL) && !snapshots.has(yesterday)) {
            log.info("No snapshot for {}: taking it now", yesterday);
            executor.execute(() -> snapshots.snapshot(yesterday));
        }
    }
}
