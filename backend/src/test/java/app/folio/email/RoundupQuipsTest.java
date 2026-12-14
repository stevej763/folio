package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class RoundupQuipsTest {

    static final LocalDate DAY = LocalDate.of(2026, 12, 18);

    @Test
    void longerPeriodsNeedBiggerMovesToCountAsBig() {
        BigDecimal four = new BigDecimal("4");
        assertThat(RoundupQuips.BIG_UP.stream().map(q -> q.formatted("week")))
                .contains(RoundupQuips.pick(EmailKind.WEEKLY, DAY, four));
        assertThat(RoundupQuips.UP.stream().map(q -> q.formatted("month")))
                .contains(RoundupQuips.pick(EmailKind.MONTHLY, DAY, four));
        assertThat(RoundupQuips.FLAT.stream().map(q -> q.formatted("year")))
                .contains(RoundupQuips.pick(EmailKind.YEARLY, DAY, new BigDecimal("-0.9")));
    }

    @Test
    void namesThePeriodAndNeedsAChange() {
        assertThat(RoundupQuips.pick(EmailKind.WEEKLY, DAY, null)).isNull();
        for (int i = 0; i < 7; i++) {
            assertThat(RoundupQuips.pick(EmailKind.MONTHLY, DAY.plusDays(i), new BigDecimal("-2"))).doesNotContain("%s");
        }
    }
}
