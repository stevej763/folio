package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class DailyQuipsTest {

    static final LocalDate DAY = LocalDate.of(2026, 12, 11);

    @Test
    void picksFromThePoolForHowTheDayWent() {
        assertThat(DailyQuips.BIG_UP).contains(pick("2.00"));
        assertThat(DailyQuips.UP).contains(pick("1.99"));
        assertThat(DailyQuips.UP).contains(pick("0.10"));
        assertThat(DailyQuips.FLAT_DAY).contains(pick("0.09"));
        assertThat(DailyQuips.FLAT_DAY).contains(pick("-0.09"));
        assertThat(DailyQuips.DOWN).contains(pick("-0.10"));
        assertThat(DailyQuips.DOWN).contains(pick("-1.99"));
        assertThat(DailyQuips.BIG_DOWN).contains(pick("-2.00"));
    }

    @Test
    void theSameDayAlwaysGetsTheSameLineButDaysVary() {
        assertThat(pick("0.50")).isEqualTo(pick("0.50"));
        assertThat(DailyQuips.pick(DAY.plusDays(1), new BigDecimal("0.50"))).isNotEqualTo(pick("0.50"));
    }

    @Test
    void nothingWithoutAChange() {
        assertThat(DailyQuips.pick(DAY, null)).isNull();
    }

    private static String pick(String percent) {
        return DailyQuips.pick(DAY, new BigDecimal(percent));
    }
}
