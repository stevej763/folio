package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.folio.email.DailySummary.IndexMove;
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
        Email email = DailySummaryRenderer.render(summary(false), "steve", "https://folio.home");

        assertThat(email.text())
                .startsWith("Hi Steve, here's your daily portfolio update for Monday 14 Dec.\n\n"
                        + DailyQuips.pick(MON, new BigDecimal("0.80")) + "\n\nValue: £123,456.78")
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
                .contains("href=\"https://folio.home\"")
                .contains("href=\"https://folio.home/settings#email\"")
                .contains("Daily · Mon 14 Dec")
                .contains("+£980.00&nbsp; +0.80%")
                .contains("Top movers").contains("SN.L</span> Smith &amp; Nephew")
                .contains("Folio · daily update");
    }

    @Test
    void leavesOutWhatIsMissing() {
        DailySummary first = new DailySummary(MON, null, false, new BigDecimal("1000"), null, null, null, null,
                null, null, List.of(), List.of(), List.of());

        String html = DailySummaryRenderer.render(first, "steve", null).html();

        assertThat(html).contains("£1,000.00").doesNotContain("Total gain").doesNotContain("Paid in")
                .doesNotContain("Cash").doesNotContain("Top movers").doesNotContain("Against the market")
                .doesNotContain("Email settings").doesNotContain("OPEN FOLIO");
    }

    @Test
    void greetsByNameThenTheQuipInTheHtml() {
        String quip = DailyQuips.pick(MON, new BigDecimal("0.80"));
        String html = DailySummaryRenderer.render(summary(false), "steve", null).html();
        assertThat(DailyQuips.UP).contains(quip);
        int greeting = html.indexOf("Hi Steve, here&#39;s your daily portfolio update for Monday 14 Dec.");
        int line = html.indexOf(quip.replace("'", "&#39;"));
        assertThat(greeting).isPositive();
        assertThat(line).isGreaterThan(greeting).isLessThan(html.indexOf("£123,456.78"));
    }

    @Test
    void greetingWithoutAName() {
        assertThat(DailySummaryRenderer.greeting(summary(false), " ")).isEqualTo(
                "Hi, here's your daily portfolio update for Monday 14 Dec.");
    }

    @Test
    void saysWhenTheFiguresAreOld() {
        Email email = DailySummaryRenderer.render(summary(true), "steve", null);
        assertThat(email.text()).contains("No newer snapshot was taken").doesNotContain("Open Folio");
        assertThat(email.html()).contains("No newer snapshot was taken");
    }

    @Test
    void theFirstDayHasNoChange() {
        DailySummary first = new DailySummary(MON, null, false, new BigDecimal("1000"), null, null, null, null,
                null, null, List.of(), List.of(), List.of());
        assertThat(DailySummaryRenderer.render(first, "steve", null).text()).doesNotContain("Change since");
    }

    @Test
    void formatsNegativesWithAMinusSign() {
        assertThat(EmailFormat.signedPounds(new BigDecimal("-1234.5"))).isEqualTo("−£1,234.50");
        assertThat(EmailFormat.signedPercent(new BigDecimal("-0.004"), 2)).isEqualTo("0.00%");
    }

    @Test
    void saysWhetherThePortfolioBeatTheIndices() {
        Email email = DailySummaryRenderer.render(summary(false), "steve", null);

        // The portfolio is up 0.80%.
        assertThat(email.text()).contains("Against the market: You beat 2 of 3.")
                .contains("  FTSE 100  +0.40%, beat it by 0.40 pts\n")
                .contains("  FTSE 250  +1.50%, behind by 0.70 pts\n")
                .contains("  S&P 500  −0.20%, beat it by 1.00 pts\n");
        assertThat(email.html()).contains("Against the market").contains("You beat 2 of 3").contains("Your portfolio")
                .contains(">+0.40 pts<").contains(">−0.70 pts<").doesNotContain("Behind by");
    }

    @Test
    void headlinesForAllOrNone() {
        DailySummary s = summary(false);
        assertThat(DailySummaryRenderer.marketsHeadline(withIndices(s, "0.10", "-2"))).isEqualTo("You beat all 2.");
        assertThat(DailySummaryRenderer.marketsHeadline(withIndices(s, "0.90", "1"))).isEqualTo("You didn't beat any of them.");
        assertThat(DailySummaryRenderer.marketsHeadline(withIndices(s, "1"))).isEqualTo("It beat you.");
        assertThat(DailySummaryRenderer.marketsHeadline(withIndices(s, "0.5"))).isEqualTo("You beat it.");
        assertThat(DailySummaryRenderer.marketsHeadline(withIndices(s))).isNull();
    }

    private static DailySummary withIndices(DailySummary s, String... changes) {
        return new DailySummary(s.asOf(), s.baseline(), s.stale(), s.value(), s.cash(), s.dayChange(),
                s.dayChangePercent(), s.netContributed(), s.totalGain(), s.totalGainPercent(), s.gainers(),
                s.losers(), java.util.Arrays.stream(changes)
                        .map(c -> new IndexMove("Index " + c, new BigDecimal(c))).toList());
    }

    private static DailySummary summary(boolean stale) {
        return new DailySummary(MON, FRI, stale, new BigDecimal("123456.78"), new BigDecimal("1500.00"),
                new BigDecimal("980.00"), new BigDecimal("0.80"), new BigDecimal("100000.00"),
                new BigDecimal("23456.78"), new BigDecimal("23.46"),
                List.of(new Mover("Smith & Nephew <plc>", "SN.L", new BigDecimal("4.20"), new BigDecimal("120.00"))),
                List.of(new Mover("Beta", null, new BigDecimal("-3.00"), new BigDecimal("-45.50"))),
                List.of(new IndexMove("FTSE 100", new BigDecimal("0.40")), new IndexMove("FTSE 250",
                        new BigDecimal("1.50")), new IndexMove("S&P 500", new BigDecimal("-0.20"))));
    }
}
