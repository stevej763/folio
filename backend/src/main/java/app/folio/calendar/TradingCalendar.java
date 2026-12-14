package app.folio.calendar;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import app.folio.calendar.BankHolidayClient.Holiday;

/**
 * London trading days: weekdays that aren't England and Wales bank holidays. The holidays are synced from
 * GOV.UK into the database, so a failed sync keeps the ones already known; with none known it falls back to
 * weekdays only.
 */
@Service
public class TradingCalendar {

    private static final Logger log = LoggerFactory.getLogger(TradingCalendar.class);

    private final JdbcTemplate jdbc;
    private final BankHolidayClient client;
    private final TransactionTemplate tx;
    private final Clock clock = Clock.systemUTC();
    private volatile LastSync lastSync;

    public TradingCalendar(JdbcTemplate jdbc, BankHolidayClient client, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.client = client;
        this.tx = tx;
    }

    /** The outcome of the last sync since startup: how many holidays it saved, or why it failed. */
    public record LastSync(Instant at, int saved, String error) {
    }

    public record BankHoliday(LocalDate day, String title) {
    }

    /** Holidays known, the next one, the last one GOV.UK has published so far, and the last sync. */
    public record Status(long known, BankHoliday next, LocalDate knownUntil, LastSync lastSync) {
    }

    public boolean isTradingDay(LocalDate day) {
        return isWeekday(day) && !isHoliday(day);
    }

    public boolean isHoliday(LocalDate day) {
        Integer n = jdbc.queryForObject("select count(*) from bank_holiday where day = ?", Integer.class,
                Date.valueOf(day));
        return n != null && n > 0;
    }

    /** A test for trading days between the two dates (inclusive), reading the holidays once. */
    public Predicate<LocalDate> tradingDays(LocalDate from, LocalDate to) {
        Set<LocalDate> holidays = holidays(from, to);
        return day -> isWeekday(day) && !holidays.contains(day);
    }

    /** The last trading day before {@code day}. */
    public LocalDate previousTradingDay(LocalDate day) {
        Predicate<LocalDate> trading = tradingDays(day.minusDays(14), day);
        LocalDate d = day.minusDays(1);
        while (!trading.test(d)) {
            d = d.minusDays(1);
        }
        return d;
    }

    Set<LocalDate> holidays(LocalDate from, LocalDate to) {
        return jdbc.queryForList("select day from bank_holiday where day between ? and ?", LocalDate.class,
                Date.valueOf(from), Date.valueOf(to)).stream().collect(Collectors.toSet());
    }

    /**
     * Replaces the stored holidays with GOV.UK's list for the years it covers. Holidays outside that range
     * are kept, so history stays right after GOV.UK drops its oldest years.
     */
    public LastSync sync() {
        Instant now = clock.instant();
        try {
            List<Holiday> holidays = List.copyOf(client.englandAndWales().stream()
                    .filter(h -> h.date() != null && h.title() != null)
                    .collect(Collectors.toMap(Holiday::date, h -> h, (a, b) -> a, java.util.TreeMap::new)).values());
            if (holidays.isEmpty()) {
                throw new IllegalStateException("GOV.UK listed no bank holidays");
            }
            LocalDate first = holidays.stream().map(Holiday::date).min(LocalDate::compareTo).orElseThrow();
            LocalDate last = holidays.stream().map(Holiday::date).max(LocalDate::compareTo).orElseThrow();
            tx.executeWithoutResult(status -> {
                jdbc.update("delete from bank_holiday where day between ? and ?", Date.valueOf(first),
                        Date.valueOf(last));
                jdbc.batchUpdate("insert into bank_holiday (day, title, synced_at) values (?, ?, ?)",
                        holidays.stream().map(h -> new Object[] {Date.valueOf(h.date()), h.title(),
                                Timestamp.from(now)}).toList());
            });
            log.info("Synced {} bank holidays ({} to {})", holidays.size(), first, last);
            return record(new LastSync(now, holidays.size(), null));
        } catch (RuntimeException e) {
            log.warn("Bank holiday sync failed: {}", e.getMessage());
            return record(new LastSync(now, 0, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private LastSync record(LastSync sync) {
        lastSync = sync;
        return sync;
    }

    public Status status(LocalDate today) {
        Long known = jdbc.queryForObject("select count(*) from bank_holiday", Long.class);
        List<BankHoliday> next = jdbc.query("select day, title from bank_holiday where day >= ? order by day limit 1",
                (rs, i) -> new BankHoliday(rs.getObject("day", LocalDate.class), rs.getString("title")),
                Date.valueOf(today));
        LocalDate until = jdbc.queryForObject("select max(day) from bank_holiday", LocalDate.class);
        return new Status(known == null ? 0 : known, next.isEmpty() ? null : next.get(0), until, lastSync);
    }

    public static boolean isWeekday(LocalDate d) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY;
    }
}
