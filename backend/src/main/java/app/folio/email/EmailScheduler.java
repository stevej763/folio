package app.folio.email;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Checks every minute whether an email is due. It runs every day, as the weekly round-up goes out on
 * Saturdays and the monthly and yearly ones on the 1st, whatever day that is. The send time comes from the
 * database, so a fixed cron can't hold it; the "sent today" dates there also stop a restart sending twice.
 */
@Component
@ConditionalOnProperty(name = "app.email.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class EmailScheduler {

    private final EmailService email;

    public EmailScheduler(EmailService email) {
        this.email = email;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Europe/London")
    public void tick() {
        email.sendIfDue();
    }
}
