package app.folio.email;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Checks every weekday minute whether the daily email is due. The send time comes from the database, so a
 * fixed cron can't hold it; the "sent today" date there also stops a restart sending twice.
 */
@Component
@ConditionalOnProperty(name = "app.email.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class DailyEmailScheduler {

    private final DailyEmailService email;

    public DailyEmailScheduler(DailyEmailService email) {
        this.email = email;
    }

    @Scheduled(cron = "0 * * * * MON-FRI", zone = "Europe/London")
    public void tick() {
        email.sendIfDue();
    }
}
