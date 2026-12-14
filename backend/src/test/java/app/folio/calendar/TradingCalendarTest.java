package app.folio.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;

import app.folio.IntegrationTest;
import app.folio.TestCsrf;
import app.folio.calendar.BankHolidayClient.Holiday;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TradingCalendarTest extends IntegrationTest {

    static final LocalDate GOOD_FRIDAY = LocalDate.of(2027, 3, 26);
    static final LocalDate EASTER_MONDAY = LocalDate.of(2027, 3, 29);
    static final LocalDate CHRISTMAS = LocalDate.of(2026, 12, 25);
    static final LocalDate BOXING_DAY = LocalDate.of(2026, 12, 28);

    @Autowired
    TradingCalendar calendar;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from bank_holiday");
    }

    @Test
    void withNoHolidaysKnownEveryWeekdayTrades() {
        assertThat(calendar.isTradingDay(CHRISTMAS)).isTrue();
        assertThat(calendar.isTradingDay(LocalDate.of(2026, 12, 26))).isFalse(); // Saturday
        assertThat(calendar.previousTradingDay(LocalDate.of(2026, 12, 14))).isEqualTo(LocalDate.of(2026, 12, 11));
    }

    @Test
    void syncsHolidaysAndSkipsThem() {
        when(bankHolidays.englandAndWales()).thenReturn(List.of(new Holiday(CHRISTMAS, "Christmas Day"),
                new Holiday(BOXING_DAY, "Boxing Day (substitute day)"), new Holiday(GOOD_FRIDAY, "Good Friday"),
                new Holiday(EASTER_MONDAY, "Easter Monday")));

        TradingCalendar.LastSync sync = calendar.sync();

        assertThat(sync.saved()).isEqualTo(4);
        assertThat(sync.error()).isNull();
        assertThat(calendar.isTradingDay(CHRISTMAS)).isFalse();
        assertThat(calendar.isHoliday(BOXING_DAY)).isTrue();
        // Tuesday 29 Dec: the last close was Christmas Eve.
        assertThat(calendar.previousTradingDay(LocalDate.of(2026, 12, 29))).isEqualTo(LocalDate.of(2026, 12, 24));
        // Tuesday after Easter: back past the long weekend to Thursday.
        assertThat(calendar.previousTradingDay(LocalDate.of(2027, 3, 30))).isEqualTo(LocalDate.of(2027, 3, 25));

        var status = calendar.status(LocalDate.of(2026, 12, 14));
        assertThat(status.known()).isEqualTo(4);
        assertThat(status.next().title()).isEqualTo("Christmas Day");
        assertThat(status.knownUntil()).isEqualTo(EASTER_MONDAY);
    }

    @Test
    void aResyncReplacesTheYearsItCoversAndKeepsOlderOnes() {
        LocalDate old = LocalDate.of(2018, 12, 25);
        jdbc.update("insert into bank_holiday (day, title, synced_at) values (?, 'Christmas Day', now())",
                java.sql.Date.valueOf(old));
        jdbc.update("insert into bank_holiday (day, title, synced_at) values (?, 'Moved', now())",
                java.sql.Date.valueOf(LocalDate.of(2027, 1, 4)));
        when(bankHolidays.englandAndWales()).thenReturn(List.of(new Holiday(CHRISTMAS, "Christmas Day"),
                new Holiday(GOOD_FRIDAY, "Good Friday")));

        calendar.sync();

        assertThat(calendar.isHoliday(old)).isTrue();
        assertThat(calendar.isHoliday(LocalDate.of(2027, 1, 4))).isFalse();
        assertThat(calendar.isHoliday(CHRISTMAS)).isTrue();
    }

    @Test
    void aFailedSyncKeepsWhatIsKnown() {
        jdbc.update("insert into bank_holiday (day, title, synced_at) values (?, 'Christmas Day', now())",
                java.sql.Date.valueOf(CHRISTMAS));
        when(bankHolidays.englandAndWales()).thenThrow(new IllegalStateException("GOV.UK is down"));

        TradingCalendar.LastSync sync = calendar.sync();

        assertThat(sync.error()).isEqualTo("GOV.UK is down");
        assertThat(calendar.isHoliday(CHRISTMAS)).isTrue();
        assertThat(calendar.status(CHRISTMAS).lastSync().error()).isEqualTo("GOV.UK is down");
    }

    @Test
    @WithMockUser
    void statusAndSyncOverTheApi() throws Exception {
        when(bankHolidays.englandAndWales()).thenReturn(List.of(new Holiday(GOOD_FRIDAY, "Good Friday")));

        mvc.perform(post("/api/calendar/holidays/sync").with(TestCsrf.csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.known").value(1))
                .andExpect(jsonPath("$.lastSync.saved").value(1));
        mvc.perform(get("/api/calendar/holidays/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.knownUntil").value("2027-03-26"));
    }
}
