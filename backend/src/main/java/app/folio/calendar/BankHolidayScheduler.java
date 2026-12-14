package app.folio.calendar;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Syncs the bank holidays from GOV.UK at startup and then weekly. GOV.UK publishes them a year or more
 * ahead, so weekly is plenty. Off with app.ingest.enabled=false, like the other background fetching.
 */
@Component
@ConditionalOnProperty(name = "app.ingest.enabled", havingValue = "true")
public class BankHolidayScheduler {

    private final TradingCalendar calendar;
    private final TaskExecutor executor;

    public BankHolidayScheduler(TradingCalendar calendar,
                                @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.calendar = calendar;
        this.executor = executor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void atStartup() {
        executor.execute(calendar::sync);
    }

    @Scheduled(cron = "${app.holidays.sync-cron:0 15 4 * * MON}", zone = "Europe/London")
    public void weekly() {
        calendar.sync();
    }
}
