package app.folio.email;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/**
 * The emails Folio sends. The daily one goes out on trading-day mornings; the round-ups go out on Saturday
 * (weekly), the 1st (monthly) and 1 January (yearly), each covering the calendar period that contains the
 * day before.
 */
public enum EmailKind {
    DAILY, WEEKLY, MONTHLY, YEARLY;

    /** Whether this kind goes out on {@code day} (before bank holidays, which only the daily email skips). */
    public boolean sendsOn(LocalDate day) {
        return switch (this) {
            case DAILY -> day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY;
            case WEEKLY -> day.getDayOfWeek() == DayOfWeek.SATURDAY;
            case MONTHLY -> day.getDayOfMonth() == 1;
            case YEARLY -> day.getDayOfYear() == 1;
        };
    }

    /**
     * The calendar period a round-up sent on {@code today} reports: the week (Monday to Friday), month or year
     * that contains yesterday. Sent on schedule that is the period just finished; previewed mid-period it is
     * the period so far.
     */
    public Period period(LocalDate today) {
        LocalDate yesterday = today.minusDays(1);
        return switch (this) {
            case DAILY -> new Period(yesterday, yesterday);
            case WEEKLY -> {
                LocalDate monday = yesterday.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new Period(monday, monday.plusDays(4));
            }
            case MONTHLY -> new Period(yesterday.withDayOfMonth(1),
                    yesterday.with(TemporalAdjusters.lastDayOfMonth()));
            case YEARLY -> new Period(yesterday.withDayOfYear(1), yesterday.with(TemporalAdjusters.lastDayOfYear()));
        };
    }

    /** The same kind of period immediately before {@code p}. */
    public Period previous(Period p) {
        return switch (this) {
            case DAILY -> new Period(p.start().minusDays(1), p.start().minusDays(1));
            case WEEKLY -> new Period(p.start().minusWeeks(1), p.end().minusWeeks(1));
            case MONTHLY -> {
                LocalDate start = p.start().minusMonths(1);
                yield new Period(start, start.with(TemporalAdjusters.lastDayOfMonth()));
            }
            case YEARLY -> new Period(p.start().minusYears(1), p.end().minusYears(1).with(
                    TemporalAdjusters.lastDayOfYear()));
        };
    }

    /** "weekly", for messages and the API's ?kind= parameter. */
    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The kind for an API parameter; null or blank means the daily email. */
    public static EmailKind parse(String value) {
        if (value == null || value.isBlank()) {
            return DAILY;
        }
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    /** Inclusive London dates. */
    public record Period(LocalDate start, LocalDate end) {

        /** Whether the period has finished by {@code today}. */
        public boolean completeBy(LocalDate today) {
            return today.isAfter(end);
        }
    }
}
