package app.newstracker.ingest;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.TriggerContext;

/**
 * Fixed delay that polls faster during UK business hours (weekdays 06:45-18:00 London time), when
 * RNS announcements are released, and slower otherwise.
 */
public class UkBusinessHoursTrigger implements Trigger {

    static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final LocalTime OPEN = LocalTime.of(6, 45);
    private static final LocalTime CLOSE = LocalTime.of(18, 0);

    private final Duration busy;
    private final Duration quiet;
    private final Duration initialDelay;

    public UkBusinessHoursTrigger(Duration busy, Duration quiet, Duration initialDelay) {
        this.busy = busy;
        this.quiet = quiet;
        this.initialDelay = initialDelay;
    }

    @Override
    public Instant nextExecution(TriggerContext context) {
        Instant lastCompletion = context.lastCompletion();
        if (lastCompletion == null) {
            return context.getClock().instant().plus(initialDelay);
        }
        return lastCompletion.plus(isBusy(lastCompletion) ? busy : quiet);
    }

    static boolean isBusy(Instant at) {
        ZonedDateTime london = at.atZone(LONDON);
        DayOfWeek day = london.getDayOfWeek();
        LocalTime time = london.toLocalTime();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY && !time.isBefore(OPEN) && time.isBefore(CLOSE);
    }
}
