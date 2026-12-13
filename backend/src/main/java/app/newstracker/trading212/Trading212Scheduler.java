package app.newstracker.trading212;

import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import app.newstracker.config.AppProperties;
import app.newstracker.ingest.UkBusinessHoursTrigger;

/** Syncs Trading 212 holdings on a schedule: more often in UK business hours. Off with app.ingest.enabled=false. */
@Configuration
@ConditionalOnProperty(name = "app.ingest.enabled", havingValue = "true")
public class Trading212Scheduler implements SchedulingConfigurer {

    private static final Duration FIRST_RUN = Duration.ofSeconds(5);

    private final Trading212SyncService sync;
    private final AppProperties props;

    public Trading212Scheduler(Trading212SyncService sync, AppProperties props) {
        this.sync = sync;
        this.props = props;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        if (!sync.isConfigured()) {
            return;
        }
        var cfg = props.providers().trading212();
        registrar.addTriggerTask(() -> sync.sync(false),
                new UkBusinessHoursTrigger(cfg.interval(), cfg.quietInterval(), FIRST_RUN));
    }
}
