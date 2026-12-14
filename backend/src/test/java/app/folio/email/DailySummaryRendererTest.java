package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.folio.email.DailySummary.Mover;
import app.folio.email.DailySummaryRenderer.Email;

class DailySummaryRendererTest {

    static final LocalDate MON = LocalDate.of(2026, 12, 14);
    static final LocalDate FRI = LocalDate.of(2026, 12, 11);

    @Test
    void subjectNamesTheDayOfTheClose() {
        assertThat(DailySummaryRenderer.subject(summary(false))).isEqualTo("Daily Portfolio Update for Monday 14 Dec");
    }

    @Test
    void textAndHtmlCarryTheFiguresAndMovers() {
        Email email = DailySummaryRenderer.render(summary(false), "https://folio.home");

        assertThat(email.text())
                .contains("Value: £123,456.78")
                .contains("Change since Fri 11 Dec: +£980.00 (+0.80%)")
                .contains("Total gain: +£23,456.78 (+23.46%) on £100,000.00 paid in")
                .contains("Top gainers\n  Smith & Nephew <plc> (SN.L)  +4.20%, +£120.00")
                .contains("Top fallers\n  Beta  −3.00%, −£45.50")
                .contains("Open Folio: https://folio.home")
                .doesNotContain("No newer snapshot");
        assertThat(email.html())
                .contains("£123,456.78")
                .contains("Smith &amp; Nephew &lt;plc&gt;")
                .doesNotContain("<plc>")
                .contains("href=\"https://folio.home\"");
    }

    @Test
    void includesTheDaysQuipInBothParts() {
        String quip = DailyQuips.pick(MON, new BigDecimal("0.80"));
        Email email = DailySummaryRenderer.render(summary(false), null);
        assertThat(DailyQuips.UP).contains(quip);
        assertThat(email.text()).contains("(+0.80%)\n" + quip + "\n");
        assertThat(email.html()).contains(quip.replace("'", "&#39;"));
    }

    @Test
    void saysWhenTheFiguresAreOld() {
        Email email = DailySummaryRenderer.render(summary(true), null);
        assertThat(email.text()).contains("No newer snapshot was taken").doesNotContain("Open Folio");
        assertThat(email.html()).contains("No newer snapshot was taken");
    }

    @Test
    void theFirstDayHasNoChange() {
        DailySummary first = new DailySummary(MON, null, false, new BigDecimal("1000"), null, null, null, null,
                null, null, List.of(), List.of());
        assertThat(DailySummaryRenderer.render(first, null).text()).doesNotContain("Change since");
    }

    @Test
    void formatsNegativesWithAMinusSign() {
        assertThat(DailySummaryRenderer.signedPounds(new BigDecimal("-1234.5"))).isEqualTo("−£1,234.50");
        assertThat(DailySummaryRenderer.signedPercent(new BigDecimal("-0.004"), 2)).isEqualTo("0.00%");
    }

    private static DailySummary summary(boolean stale) {
        return new DailySummary(MON, FRI, stale, new BigDecimal("123456.78"), new BigDecimal("1500.00"),
                new BigDecimal("980.00"), new BigDecimal("0.80"), new BigDecimal("100000.00"),
                new BigDecimal("23456.78"), new BigDecimal("23.46"),
                List.of(new Mover("Smith & Nephew <plc>", "SN.L", new BigDecimal("4.20"), new BigDecimal("120.00"))),
                List.of(new Mover("Beta", null, new BigDecimal("-3.00"), new BigDecimal("-45.50"))));
    }
}
