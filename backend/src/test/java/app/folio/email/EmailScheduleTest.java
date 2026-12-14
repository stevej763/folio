package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import app.folio.history.PortfolioSnapshotService;

class EmailScheduleTest {

    static final LocalDate TUE = LocalDate.of(2026, 12, 15);
    static final LocalTime HALF_SEVEN = LocalTime.of(7, 30);

    @Test
    void dueFromTheSendTimeForFourHours() {
        EmailSettings s = settings(true, null, null);
        assertThat(due(s, TUE.atTime(7, 29))).isFalse();
        assertThat(due(s, TUE.atTime(7, 30))).isTrue();
        assertThat(due(s, TUE.atTime(11, 29))).isTrue();
        assertThat(due(s, TUE.atTime(11, 30))).isFalse();
    }

    @Test
    void notWhenOffOrWithoutARecipient() {
        assertThat(due(settings(false, null, null), TUE.atTime(8, 0))).isFalse();
        assertThat(due(new EmailSettings(true, null, HALF_SEVEN, null, null), TUE.atTime(8, 0))).isFalse();
    }

    @Test
    void notAtWeekends() {
        assertThat(due(settings(true, null, null), LocalDate.of(2026, 12, 19).atTime(8, 0))).isFalse();
        assertThat(due(settings(true, null, null), LocalDate.of(2026, 12, 20).atTime(8, 0))).isFalse();
    }

    @Test
    void onceADay() {
        assertThat(due(settings(true, TUE, null), TUE.atTime(8, 0))).isFalse();
        assertThat(due(settings(true, TUE.minusDays(1), null), TUE.atTime(8, 0))).isTrue();
    }

    @Test
    void waitsAfterAFailedAttempt() {
        Instant failed = instant(TUE.atTime(7, 30));
        assertThat(due(settings(true, null, failed), TUE.atTime(7, 44))).isFalse();
        assertThat(due(settings(true, null, failed), TUE.atTime(7, 45))).isTrue();
    }

    @Test
    void roundupsGoOutOnTheirOwnDaysIncludingWeekends() {
        LocalDate sat = LocalDate.of(2026, 12, 19);
        LocalDate fri1Jan = LocalDate.of(2027, 1, 1);
        assertThat(roundupDue(EmailKind.WEEKLY, sat.atTime(8, 0), null)).isTrue();
        assertThat(roundupDue(EmailKind.WEEKLY, TUE.atTime(8, 0), null)).isFalse();
        assertThat(roundupDue(EmailKind.MONTHLY, fri1Jan.atTime(8, 0), null)).isTrue();
        assertThat(roundupDue(EmailKind.YEARLY, fri1Jan.atTime(8, 0), null)).isTrue();
        assertThat(roundupDue(EmailKind.YEARLY, LocalDate.of(2027, 2, 1).atTime(8, 0), null)).isFalse();
        assertThat(roundupDue(EmailKind.WEEKLY, sat.atTime(7, 0), null)).isFalse();
        assertThat(roundupDue(EmailKind.WEEKLY, sat.atTime(8, 0), sat)).isFalse(); // already sent
    }

    private static boolean roundupDue(EmailKind kind, LocalDateTime london, LocalDate lastSentOn) {
        return EmailService.isDue(kind, true, "me@example.com", HALF_SEVEN, lastSentOn, null, london,
                instant(london));
    }

    private static EmailSettings settings(boolean enabled, LocalDate lastSentOn, Instant lastAttemptAt) {
        return new EmailSettings(enabled, "me@example.com", HALF_SEVEN, lastSentOn, lastAttemptAt);
    }

    private static boolean due(EmailSettings s, LocalDateTime london) {
        return EmailService.isDue(s, london, instant(london));
    }

    private static Instant instant(LocalDateTime london) {
        return london.atZone(PortfolioSnapshotService.LONDON).toInstant();
    }
}
