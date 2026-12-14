package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import app.folio.IntegrationTest;
import app.folio.email.PeriodSummary.MonthRow;
import app.folio.email.PeriodSummary.Payment;

class PeriodSummaryServiceTest extends IntegrationTest {

    // Week of Mon 14 to Fri 18 Dec 2026; the weekly goes out on Sat 19 Dec.
    static final LocalDate PREV_FRI = LocalDate.of(2026, 12, 11);
    static final LocalDate MON = LocalDate.of(2026, 12, 14);
    static final LocalDate TUE = LocalDate.of(2026, 12, 15);
    static final LocalDate WED = LocalDate.of(2026, 12, 16);
    static final LocalDate THU = LocalDate.of(2026, 12, 17);
    static final LocalDate FRI = LocalDate.of(2026, 12, 18);
    static final LocalDate SAT = LocalDate.of(2026, 12, 19);

    @Autowired
    PeriodSummaryService service;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from position_snapshot");
        jdbc.update("delete from portfolio_snapshot");
        jdbc.update("delete from broker_transaction");
        jdbc.update("delete from broker_dividend");
        jdbc.update("delete from broker_order");
        jdbc.update("delete from bank_holiday");
        jdbc.update("delete from index_snapshot");
    }

    @Test
    void nothingWithoutSnapshots() {
        assertThat(service.summary(EmailKind.WEEKLY, SAT)).isEmpty();
        portfolio(LocalDate.of(2026, 12, 21), "1000.00");
        assertThat(service.summary(EmailKind.WEEKLY, SAT)).isEmpty(); // only after the week
    }

    @Test
    void notForTheDailyEmail() {
        assertThatThrownBy(() -> service.summary(EmailKind.DAILY, SAT)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void comparesTheWeeksLastCloseWithTheWeekBeforesNetOfDeposits() {
        deposit(PREV_FRI.minusDays(30), "1000.00");
        deposit(WED, "100.00");
        portfolio(PREV_FRI.minusWeeks(1), "990.00");
        portfolio(PREV_FRI, "1000.00");
        portfolio(MON, "1010.00");
        portfolio(TUE, "990.00");
        portfolio(WED, "1100.00"); // £100 of that was paid in: +£10 on the day
        portfolio(THU, "1130.00");
        portfolio(FRI, "1120.00");
        portfolio(SAT, "1120.00"); // weekend snapshots repeat Friday's close and are ignored

        PeriodSummary s = service.summary(EmailKind.WEEKLY, SAT).orElseThrow();

        assertThat(s.complete()).isTrue();
        assertThat(s.asOf()).isEqualTo(FRI);
        assertThat(s.value()).isEqualByComparingTo("1120.00");
        assertThat(s.change().from()).isEqualTo(PREV_FRI);
        assertThat(s.change().sinceTrackingBegan()).isFalse();
        assertThat(s.change().amount()).isEqualByComparingTo("20.00");
        assertThat(s.change().percent()).isEqualByComparingTo("2.00");
        assertThat(s.previous().amount()).isEqualByComparingTo("10.00");
        assertThat(s.totalGain()).isEqualByComparingTo("20.00");
        assertThat(s.bestDay().date()).isEqualTo(THU);
        assertThat(s.bestDay().amount()).isEqualByComparingTo("30.00");
        assertThat(s.worstDay().date()).isEqualTo(TUE);
        assertThat(s.worstDay().amount()).isEqualByComparingTo("-20.00");
        assertThat(s.newHigh().date()).isEqualTo(THU);
        assertThat(s.activity().paidIn()).isEqualByComparingTo("100.00");
        assertThat(s.year()).isNull();
    }

    @Test
    void aWeekWhenTrackingBeganSaysSo() {
        portfolio(WED, "1000.00");
        portfolio(FRI, "1050.00");

        PeriodSummary s = service.summary(EmailKind.WEEKLY, SAT).orElseThrow();

        assertThat(s.change().sinceTrackingBegan()).isTrue();
        assertThat(s.change().from()).isEqualTo(WED);
        assertThat(s.change().percent()).isEqualByComparingTo("5.00");
        assertThat(s.previous()).isNull();
        assertThat(s.newHigh()).isNull(); // nothing before it to beat
    }

    @Test
    void aWeekPreviewedMidweekIsTheWeekSoFar() {
        portfolio(PREV_FRI, "1000.00");
        portfolio(MON, "1010.00");
        portfolio(TUE, "1020.00");

        PeriodSummary s = service.summary(EmailKind.WEEKLY, WED).orElseThrow();

        assertThat(s.complete()).isFalse();
        assertThat(s.asOf()).isEqualTo(TUE);
        assertThat(s.change().amount()).isEqualByComparingTo("20.00");
    }

    @Test
    void listsDividendsAndTradesInTheWeekAndEstimatesTheNextWeeks() {
        portfolio(PREV_FRI, "1000.00");
        portfolio(FRI, "1000.00");
        position(FRI, "ISA", "VOD_EQ", "200");
        dividend("ISA", "VOD_EQ", "Vodafone", TUE, "12.34", "100");
        dividend("ISA", "BP_EQ", "BP", WED, "5.00", "10");
        // Paid a year ago in the coming week, when 100 shares were held; 200 are now.
        dividend("ISA", "VOD_EQ", "Vodafone", LocalDate.of(2025, 12, 22), "10.00", "100");
        // A year ago too, but not held any more.
        dividend("ISA", "BP_EQ", "BP", LocalDate.of(2025, 12, 23), "3.00", "10");
        order("ISA", "BUY", "Vodafone", MON, "250.00", null);
        order("ISA", "SELL", "BP", THU, "180.00", "-12.50");

        PeriodSummary s = service.summary(EmailKind.WEEKLY, SAT).orElseThrow();

        assertThat(s.dividends().total()).isEqualByComparingTo("17.34");
        assertThat(s.dividends().payments()).extracting(Payment::name).containsExactly("Vodafone", "BP");
        assertThat(s.activity().tradeCount()).isEqualTo(2);
        assertThat(s.activity().bought()).isEqualByComparingTo("250.00");
        assertThat(s.activity().sold()).isEqualByComparingTo("180.00");
        assertThat(s.activity().realisedPl()).isEqualByComparingTo("-12.50");
        assertThat(s.upcoming().from()).isEqualTo(SAT);
        assertThat(s.upcoming().to()).isEqualTo(FRI.plusDays(7));
        assertThat(s.upcoming().payments()).singleElement().satisfies(p -> {
            assertThat(p.name()).isEqualTo("Vodafone");
            assertThat(p.paidOn()).isEqualTo(LocalDate.of(2026, 12, 22));
            assertThat(p.amount()).isEqualByComparingTo("20.00");
        });
    }

    @Test
    void aMonthlyOnTheFirstEstimatesNextMonthsDividends() {
        LocalDate nov30 = LocalDate.of(2026, 11, 30);
        portfolio(LocalDate.of(2026, 10, 30), "900.00");
        portfolio(nov30, "1000.00");
        position(nov30, "ISA", "VOD_EQ", "100");
        dividend("ISA", "VOD_EQ", "Vodafone", LocalDate.of(2025, 12, 5), "8.00", "100");

        PeriodSummary s = service.summary(EmailKind.MONTHLY, LocalDate.of(2026, 12, 1)).orElseThrow();

        assertThat(s.period().start()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(s.change().amount()).isEqualByComparingTo("100.00");
        assertThat(s.lastYear()).isNull();
        assertThat(s.upcoming().from()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(s.upcoming().total()).isEqualByComparingTo("8.00");
    }

    @Test
    void theYearReviewComparesTradingHistoryWithTheYearBeforeEvenWithoutSnapshots() {
        LocalDate nov30 = LocalDate.of(2026, 11, 30);
        LocalDate dec14 = LocalDate.of(2026, 12, 14);
        LocalDate dec31 = LocalDate.of(2026, 12, 31);
        portfolio(nov30, "950.00", "900.00");
        portfolio(dec14, "1000.00", "900.00");
        portfolio(dec31, "1100.00", "900.00");
        position(dec31, "ISA", "VOD_EQ", "100");
        deposit(LocalDate.of(2025, 3, 1), "500.00");
        deposit(LocalDate.of(2026, 3, 1), "400.00");
        dividend("ISA", "VOD_EQ", "Vodafone", LocalDate.of(2025, 6, 1), "6.00", "100");
        dividend("ISA", "VOD_EQ", "Vodafone", LocalDate.of(2026, 6, 1), "9.00", "100");
        dividend("ISA", "BP_EQ", "BP", LocalDate.of(2026, 8, 1), "18.00", "10");
        order("ISA", "SELL", "BP", LocalDate.of(2026, 9, 1), "200.00", "40.00");

        PeriodSummary s = service.summary(EmailKind.YEARLY, LocalDate.of(2027, 1, 1)).orElseThrow();
        PeriodSummary.YearReview y = s.year();

        assertThat(y.year()).isEqualTo(2026);
        assertThat(s.change().sinceTrackingBegan()).isTrue();
        assertThat(s.change().from()).isEqualTo(nov30);
        assertThat(s.change().amount()).isEqualByComparingTo("150.00");
        assertThat(y.thisYear().paidIn()).isEqualByComparingTo("400.00");
        assertThat(y.lastYear().paidIn()).isEqualByComparingTo("500.00");
        assertThat(y.thisYear().dividends()).isEqualByComparingTo("27.00");
        assertThat(y.lastYear().dividends()).isEqualByComparingTo("6.00");
        assertThat(y.lastYear().valueChange()).isNull();
        assertThat(y.thisYear().realisedPl()).isEqualByComparingTo("40.00");
        assertThat(y.thisYear().trades()).isEqualTo(1);
        assertThat(y.topPayers()).extracting(Payment::name).containsExactly("BP", "Vodafone");
        assertThat(y.yieldOnCost()).isEqualByComparingTo("3.00"); // £27 on £900
        assertThat(y.expectedNextYear()).isEqualByComparingTo("9.00"); // BP isn't held any more
        assertThat(y.months()).extracting(MonthRow::month).containsExactly(YearMonth.of(2026, 6),
                YearMonth.of(2026, 8), YearMonth.of(2026, 11), YearMonth.of(2026, 12));
        MonthRow december = y.months().getLast();
        assertThat(december.close()).isEqualByComparingTo("1100.00");
        assertThat(december.change()).isEqualByComparingTo("150.00");
        assertThat(y.months().get(2).change()).isNull(); // November is when tracking began
        assertThat(y.high().value()).isEqualByComparingTo("1100.00");
        assertThat(y.low().date()).isEqualTo(nov30);
    }

    private void portfolio(LocalDate day, String value) {
        portfolio(day, value, value);
    }

    private void portfolio(LocalDate day, String value, String cost) {
        BigDecimal v = new BigDecimal(value);
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, invested_value,
                    invested_cost, taken_at)
                values (?, 'ISA', 'GBP', ?, 0, ?, ?, now())""", Date.valueOf(day), v, v, new BigDecimal(cost));
    }

    private void deposit(LocalDate day, String amount) {
        jdbc.update("""
                insert into broker_transaction (account, reference, type, amount, currency, occurred_at)
                values ('ISA', ?, 'DEPOSIT', ?, 'GBP', ?)""", "ref-" + day, new BigDecimal(amount), noon(day));
    }

    private void position(LocalDate day, String account, String ticker, String quantity) {
        jdbc.update("""
                insert into position_snapshot (as_of, account, broker_ticker, quantity, current_price,
                    price_currency, wallet_currency, wallet_value, wallet_cost)
                values (?, ?, ?, ?, 1, 'GBP', 'GBP', 1, 1)""", Date.valueOf(day), account, ticker,
                new BigDecimal(quantity));
    }

    private void dividend(String account, String ticker, String name, LocalDate day, String amount, String quantity) {
        jdbc.update("""
                insert into broker_dividend (account, reference, broker_ticker, name, amount, currency, quantity,
                    paid_on)
                values (?, ?, ?, ?, ?, 'GBP', ?, ?)""", account, ticker + "-" + day, ticker, name,
                new BigDecimal(amount), new BigDecimal(quantity), noon(day));
    }

    private void order(String account, String side, String name, LocalDate day, String value, String realisedPl) {
        jdbc.update("""
                insert into broker_order (account, order_id, broker_ticker, name, side, quantity, filled_at,
                    wallet_currency, net_value, realised_pl)
                values (?, ?, ?, ?, ?, 1, ?, 'GBP', ?, ?)""", account, day.toEpochDay() * 10 + side.length(),
                name.toUpperCase() + "_EQ", name, side, noon(day), new BigDecimal(value),
                realisedPl == null ? null : new BigDecimal(realisedPl));
    }

    private static Timestamp noon(LocalDate day) {
        return Timestamp.valueOf(day.atTime(12, 0));
    }
}
