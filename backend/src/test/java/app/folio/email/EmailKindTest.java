package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import app.folio.email.EmailKind.Period;

class EmailKindTest {

    // 19 Dec 2026 is a Saturday.
    static final LocalDate SAT = LocalDate.of(2026, 12, 19);

    @Test
    void sendsOnItsOwnDay() {
        assertThat(EmailKind.WEEKLY.sendsOn(SAT)).isTrue();
        assertThat(EmailKind.WEEKLY.sendsOn(SAT.plusDays(1))).isFalse();
        assertThat(EmailKind.DAILY.sendsOn(SAT)).isFalse();
        assertThat(EmailKind.DAILY.sendsOn(SAT.plusDays(2))).isTrue();
        assertThat(EmailKind.MONTHLY.sendsOn(LocalDate.of(2027, 1, 1))).isTrue();
        assertThat(EmailKind.MONTHLY.sendsOn(LocalDate.of(2026, 12, 2))).isFalse();
        // 1 Jan 2028 is a Saturday: the yearly, monthly and weekly all go out.
        LocalDate newYear = LocalDate.of(2028, 1, 1);
        assertThat(EmailKind.YEARLY.sendsOn(newYear)).isTrue();
        assertThat(EmailKind.MONTHLY.sendsOn(newYear)).isTrue();
        assertThat(EmailKind.WEEKLY.sendsOn(newYear)).isTrue();
        assertThat(EmailKind.YEARLY.sendsOn(LocalDate.of(2027, 2, 1))).isFalse();
    }

    @Test
    void aSaturdayWeeklyCoversMondayToFriday() {
        assertThat(EmailKind.WEEKLY.period(SAT))
                .isEqualTo(new Period(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 18)));
        assertThat(EmailKind.WEEKLY.period(SAT).completeBy(SAT)).isTrue();
        // Previewed on a Wednesday: the week so far.
        Period sofar = EmailKind.WEEKLY.period(LocalDate.of(2026, 12, 16));
        assertThat(sofar.start()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(sofar.completeBy(LocalDate.of(2026, 12, 16))).isFalse();
        assertThat(EmailKind.WEEKLY.previous(EmailKind.WEEKLY.period(SAT)))
                .isEqualTo(new Period(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 11)));
    }

    @Test
    void aMonthlyOnTheFirstCoversLastMonth() {
        Period december = EmailKind.MONTHLY.period(LocalDate.of(2027, 1, 1));
        assertThat(december).isEqualTo(new Period(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
        assertThat(EmailKind.MONTHLY.previous(new Period(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31))))
                .isEqualTo(new Period(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28)));
    }

    @Test
    void aYearlyOnNewYearsDayCoversLastYear() {
        Period y = EmailKind.YEARLY.period(LocalDate.of(2027, 1, 1));
        assertThat(y).isEqualTo(new Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)));
        assertThat(EmailKind.YEARLY.previous(y))
                .isEqualTo(new Period(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31)));
    }

    @Test
    void parsesTheApiParameter() {
        assertThat(EmailKind.parse(null)).isEqualTo(EmailKind.DAILY);
        assertThat(EmailKind.parse("weekly")).isEqualTo(EmailKind.WEEKLY);
    }
}
