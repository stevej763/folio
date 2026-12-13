package app.newstracker.ingest;

import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.transaction.event.TransactionalEventListener;

import app.newstracker.config.AppProperties;
import app.newstracker.watchlist.WatchlistItemAdded;

/**
 * Polls every provider at its configured interval (app.ingest.intervals), staggering first runs, and
 * backfills companies as they are added. Disabled with app.ingest.enabled=false.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.ingest.enabled", havingValue = "true")
public class IngestScheduler implements SchedulingConfigurer {

    private static final Duration FIRST_RUN = Duration.ofSeconds(15);
    private static final Duration STAGGER = Duration.ofSeconds(10);

    private final IngestService ingest;
    private final AppProperties props;

    public IngestScheduler(IngestService ingest, AppProperties props) {
        this.ingest = ingest;
        this.props = props;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        Duration initialDelay = FIRST_RUN;
        for (IngestService.ProviderInfo provider : ingest.providers()) {
            String name = provider.name();
            Duration interval = props.ingest().intervalFor(name);
            Runnable task = () -> ingest.run(name);
            var quiet = props.ingest().quietIntervalFor(name);
            if (quiet.isPresent()) {
                registrar.addTriggerTask(task, new UkBusinessHoursTrigger(interval, quiet.get(), initialDelay));
            } else {
                registrar.addFixedDelayTask(new FixedDelayTask(task, interval, initialDelay));
            }
            initialDelay = initialDelay.plus(STAGGER);
        }
    }

    @Async
    @TransactionalEventListener
    void backfillNewCompany(WatchlistItemAdded event) {
        ingest.backfill(event.companyId());
    }
}
