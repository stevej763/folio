package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;
import app.folio.email.DailySummaryRenderer.Email;
import app.folio.email.EmailKind.Period;
import app.folio.email.PeriodSummary.Activity;
import app.folio.email.PeriodSummary.Change;
import app.folio.email.PeriodSummary.Close;
import app.folio.email.PeriodSummary.DayMove;
import app.folio.email.PeriodSummary.Dividends;
import app.folio.email.PeriodSummary.MonthRow;
import app.folio.email.PeriodSummary.Payment;
import app.folio.email.PeriodSummary.Trade;
import app.folio.email.PeriodSummary.Upcoming;
import app.folio.email.PeriodSummary.YearFigures;
import app.folio.email.PeriodSummary.YearReview;

class RoundupRendererTest {

    static final LocalDate PREV_FRI = LocalDate.of(2026, 12, 11);
    static final LocalDate MON = LocalDate.of(2026, 12, 14);
    static final LocalDate FRI = LocalDate.of(2026, 12, 18);
    static final Period WEEK = new Period(MON, FRI);

    @Test
    void subjectsNameThePeriod() {
        assertThat(RoundupRenderer.subject(weekly(true))).isEqualTo("Weekly Portfolio Round-up for w/e 18 Dec");
        assertThat(RoundupRenderer.subject(weekly(false))).isEqualTo("Weekly Portfolio Round-up for w/e 18 Dec (so far)");
        assertThat(RoundupRenderer.subject(monthly())).isEqualTo("Monthly Portfolio Round-up for November");
        assertThat(RoundupRenderer.subject(yearly())).isEqualTo("2026 Portfolio Review");
    }

    @Test
    void theWeeklyCarriesEverySection() {
        Email email = RoundupRenderer.render(weekly(true), "steve", "https://folio.home");

        assertThat(email.text())
                .startsWith("Hi Steve, here's your weekly round-up for the week ending Friday 18 Dec.\n\n"
                        + RoundupQuips.pick(EmailKind.WEEKLY, FRI, new BigDecimal("2.00")) + "\n\n£1,120.00\n")
                .contains("+£20.00 (+2.00%) this week since Fri 11 Dec")
                .contains("Last week: −£5.00 (−0.50%)")
                .contains("Against the market — You beat it.\n  Your portfolio  +2.00%\n  FTSE 100  +1.00%  Beat it by 1.00 pts")
                .contains("Best: Thu 17 Dec  +£30.00 (+2.73%)")
                .contains("New high: Thu 17 Dec  £1,130.00")
                .contains("Top gainers\n  Alpha plc (ALP.L)  +4.00%  +£12.00")
                .contains("Dividends received — £12.34 in all\n  Vodafone  Tue 15 Dec  £12.34")
                .contains("Paid in  £100.00")
                .contains("Sold BP  Thu 17 Dec  £180.00 (−£12.50)")
                .contains("Dividends expected Sat 19 Dec to Fri 25 Dec — about £20.00, going by last year's payments\n"
                        + "  Vodafone  around Tue 22 Dec  £20.00")
                .endsWith("Open Folio: https://folio.home\n");
        assertThat(email.html()).contains("£1,120.00").contains(">+1.00 pts<").doesNotContain("Beat it by")
                .contains("Weekly · w/e Fri 18 Dec").contains("this week, ")
                .contains("ALP.L</span> Alpha plc").contains("▲ Gainers").doesNotContain("▼ Fallers")
                .contains("Dividends expected · 19–25 Dec").contains("~£20.00").contains("~Tue 22 Dec")
                .contains("Estimated from last year&#39;s payments.").doesNotContain("around ")
                .contains("1 trade · £100.00 paid in").contains(">SELL<").contains(">IN<")
                .contains("href=\"https://folio.home\"").contains("href=\"https://folio.home/settings#email\"")
                .contains("Folio · weekly round-up");
    }

    @Test
    void sinceTrackingBeganAndNoUpcomingDividends() {
        PeriodSummary s = weekly(true);
        PeriodSummary started = new PeriodSummary(s.kind(), s.period(), true, FRI, s.value(), null, null, null, null,
                new Change(LocalDate.of(2026, 12, 16), FRI, new BigDecimal("50"), new BigDecimal("5.00"), true), null,
                null, List.of(), List.of(), List.of(), null, null, null, Dividends.NONE,
                new Activity(BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        List.of()), new Upcoming(FRI.plusDays(1), FRI.plusDays(7), BigDecimal.ZERO, List.of()), null);

        String text = RoundupRenderer.render(started, null, null).text();

        assertThat(text).startsWith("Hi, here's your weekly round-up")
                .contains("+£50.00 (+5.00%) this week since tracking began on Wed 16 Dec")
                .contains("No dividends expected Sat 19 Dec to Fri 25 Dec, going by last year's payments.")
                .doesNotContain("Last week").doesNotContain("Activity").doesNotContain("Open Folio");
    }

    @Test
    void theMonthlyComparesWithTheMonthBeforeAndLastYear() {
        String text = RoundupRenderer.render(monthly(), "steve", null).text();
        assertThat(text).startsWith("Hi Steve, here's your monthly round-up for November 2026.")
                .contains("October: +£10.00 (+1.00%) · November 2025: +£3.00 (+0.50%)")
                .contains("Dividends expected in December");
    }

    @Test
    void theYearReviewComparesTheYears() {
        String text = RoundupRenderer.render(yearly(), "steve", null).text();
        assertThat(text).startsWith("Hi Steve, here's your review of 2026.")
                .contains("2026 against 2025 — investment return since tracking began on Mon 30 Nov\n"
                        + "  2026  2025\n"
                        + "  Investment return  +£150.00 (+15.79%)  —\n"
                        + "  Paid in  £400.00  £500.00\n"
                        + "  Dividends  £27.00  £6.00\n"
                        + "  Realised gains  +£40.00  £0.00\n"
                        + "  Trades  1  0")
                .contains("Month by month — high £1,100 on Thu 31 Dec, low £950 on Mon 30 Nov\n  Jun  £9.00 div")
                .contains("  Dec  £1,100  +10.0%")
                .contains("Top dividend payers — £27.00 in all, 3.00% on cost\n  BP  £18.00\n  Vodafone  £9.00")
                .contains("expect about £9 in dividends in 2027")
                .contains("Trading — 1 trade");
    }

    @Test
    void theYearReviewDrawsTheMonthsAndHighlightsNextYear() {
        String html = RoundupRenderer.render(yearly(), "steve", null).html();

        assertThat(html).contains("Yearly · 2026 in review").contains("Portfolio value · 31 Dec 2026")
                .contains("2026 against 2025").contains("Investment return since tracking began on Mon 30 Nov.")
                .contains("HIGH</span> £1,100").contains("LOW</span> £950")
                .doesNotContain(" div<").contains("~£9").contains("Expected in 2027")
                .contains("3.00% on cost").contains("Folio · year in review");
        // Only December changed, so its bar is the longest there can be.
        assertThat(html).containsOnlyOnce("width=\"56\" height=\"8\" bgcolor=\"" + EmailFormat.UP);
    }

    private static PeriodSummary weekly(boolean complete) {
        return new PeriodSummary(EmailKind.WEEKLY, WEEK, complete, FRI, new BigDecimal("1120.00"),
                new BigDecimal("50.00"), new BigDecimal("1100.00"), new BigDecimal("20.00"), new BigDecimal("1.82"),
                new Change(PREV_FRI, FRI, new BigDecimal("20.00"), new BigDecimal("2.00"), false),
                new Change(PREV_FRI.minusWeeks(1), PREV_FRI, new BigDecimal("-5.00"), new BigDecimal("-0.50"), false),
                null, List.of(new Mover("Alpha plc", "ALP.L", new BigDecimal("4.00"), new BigDecimal("12.00"))),
                List.of(), List.of(new IndexMove("FTSE 100", new BigDecimal("1.00"))),
                new DayMove(FRI.minusDays(1), new BigDecimal("30.00"), new BigDecimal("2.73")), null,
                new Close(FRI.minusDays(1), new BigDecimal("1130.00")),
                new Dividends(new BigDecimal("12.34"),
                        List.of(new Payment(MON.plusDays(1), "Vodafone", "VOD.L", new BigDecimal("12.34")))),
                new Activity(new BigDecimal("100.00"), BigDecimal.ZERO, 1, BigDecimal.ZERO, new BigDecimal("180.00"),
                        new BigDecimal("-12.50"), List.of(new Trade(FRI.minusDays(1), "SELL", "BP", "BP.L",
                                new BigDecimal("180.00"), new BigDecimal("-12.50")))),
                new Upcoming(FRI.plusDays(1), FRI.plusDays(7), new BigDecimal("20.00"),
                        List.of(new Payment(LocalDate.of(2026, 12, 22), "Vodafone", "VOD.L", new BigDecimal("20.00")))),
                null);
    }

    private static PeriodSummary monthly() {
        LocalDate end = LocalDate.of(2026, 11, 30);
        return new PeriodSummary(EmailKind.MONTHLY, new Period(LocalDate.of(2026, 11, 1), end), true, end,
                new BigDecimal("1000"), null, null, null, null,
                new Change(LocalDate.of(2026, 10, 30), end, new BigDecimal("20"), new BigDecimal("2.00"), false),
                new Change(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 30), new BigDecimal("10"),
                        new BigDecimal("1.00"), false),
                new Change(LocalDate.of(2025, 10, 31), LocalDate.of(2025, 11, 28), new BigDecimal("3"),
                        new BigDecimal("0.50"), false),
                List.of(), List.of(), List.of(), null, null, null, Dividends.NONE,
                new Activity(BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        List.of()),
                new Upcoming(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), new BigDecimal("8"),
                        List.of(new Payment(LocalDate.of(2026, 12, 5), "Vodafone", null, new BigDecimal("8.00")))),
                null);
    }

    private static PeriodSummary yearly() {
        LocalDate nov30 = LocalDate.of(2026, 11, 30);
        LocalDate dec31 = LocalDate.of(2026, 12, 31);
        Change change = new Change(nov30, dec31, new BigDecimal("150.00"), new BigDecimal("15.79"), true);
        YearReview y = new YearReview(2026,
                new YearFigures(change, new BigDecimal("400.00"), new BigDecimal("27.00"), new BigDecimal("40.00"), 1),
                new YearFigures(null, new BigDecimal("500.00"), new BigDecimal("6.00"), BigDecimal.ZERO, 0),
                List.of(new MonthRow(YearMonth.of(2026, 6), null, null, null, new BigDecimal("9.00")),
                        new MonthRow(YearMonth.of(2026, 11), new BigDecimal("950"), null, null, null),
                        new MonthRow(YearMonth.of(2026, 12), new BigDecimal("1100"), new BigDecimal("150"),
                                new BigDecimal("10.00"), null)),
                null, null, new Close(dec31, new BigDecimal("1100")), new Close(nov30, new BigDecimal("950")),
                List.of(new Payment(LocalDate.of(2026, 8, 1), "BP", null, new BigDecimal("18.00")),
                        new Payment(LocalDate.of(2026, 6, 1), "Vodafone", null, new BigDecimal("9.00"))),
                new BigDecimal("3.00"), new BigDecimal("9.00"));
        return new PeriodSummary(EmailKind.YEARLY, new Period(LocalDate.of(2026, 1, 1), dec31), true, dec31,
                new BigDecimal("1100"), null, null, null, null, change, null, null, List.of(), List.of(), List.of(),
                null, null, null, new Dividends(new BigDecimal("27.00"), List.of()),
                new Activity(BigDecimal.ZERO, BigDecimal.ZERO, 1, BigDecimal.ZERO, new BigDecimal("200.00"),
                        new BigDecimal("40.00"), List.of()), null, y);
    }
}
