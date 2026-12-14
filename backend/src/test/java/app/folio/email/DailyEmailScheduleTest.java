package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import app.folio.history.PortfolioSnapshotService;

class DailyEmailScheduleTest {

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

    private static EmailSettings settings(boolean enabled, LocalDate lastSentOn, Instant lastAttemptAt) {
        return new EmailSettings(enabled, "me@example.com", HALF_SEVEN, lastSentOn, lastAttemptAt);
    }

    private static boolean due(EmailSettings s, LocalDateTime london) {
        return DailyEmailService.isDue(s, london, instant(london));
    }

    private static Instant instant(LocalDateTime london) {
        return london.atZone(PortfolioSnapshotService.LONDON).toInstant();
    }
}
