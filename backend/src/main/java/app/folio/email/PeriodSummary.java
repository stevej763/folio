package app.folio.email;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;
import app.folio.email.EmailKind.Period;

/**
 * What a round-up reports: the portfolio over a week, month or year, from the close before the period
 * ({@code baseline}) to its last close ({@code asOf}). Amounts are GBP; any may be null when unknown.
 *
 * @param complete       false when previewed before the period has ended ("so far")
 * @param change         the period's change in value, less money paid in or taken out
 * @param previous       the period before's change, for "this week vs last week"; null without the history
 * @param lastYear       a monthly round-up's same month a year earlier; null otherwise or without the history
 * @param bestDay        the biggest one-day rise between consecutive trading-day closes; null with fewer than two
 * @param newHigh        the period's highest close, when it is the highest since tracking began; else null
 * @param dividends      dividends paid into the accounts during the period
 * @param activity       deposits, withdrawals, buys and sells during the period
 * @param upcoming       dividends expected in the next period, estimated from past payments; null for yearly
 * @param year           the extra figures in the end-of-year review; null for weekly and monthly
 */
public record PeriodSummary(EmailKind kind, Period period, boolean complete, LocalDate asOf, BigDecimal value,
                            BigDecimal cash, BigDecimal netContributed, BigDecimal totalGain,
                            BigDecimal totalGainPercent, Change change, Change previous, Change lastYear,
                            List<Mover> gainers, List<Mover> losers, List<IndexMove> indices, DayMove bestDay,
                            DayMove worstDay, Close newHigh, Dividends dividends, Activity activity,
                            Upcoming upcoming, YearReview year) {

    /**
     * A change in value between two closes, net of money paid in. {@code sinceTrackingBegan} is true when there
     * is no close before the period, so {@code from} is the first snapshot inside it.
     */
    public record Change(LocalDate from, LocalDate to, BigDecimal amount, BigDecimal percent,
                         boolean sinceTrackingBegan) {
    }

    /** One trading day's change, net of money paid in. */
    public record DayMove(LocalDate date, BigDecimal amount, BigDecimal percent) {
    }

    /** The portfolio's value at one close. */
    public record Close(LocalDate date, BigDecimal value) {
    }

    /** Dividends received: the total, and each payment, newest last. */
    public record Dividends(BigDecimal total, List<Payment> payments) {

        public static final Dividends NONE = new Dividends(BigDecimal.ZERO, List.of());
    }

    /** {@code amount} is what arrived, in pounds (after any withholding tax). */
    public record Payment(LocalDate paidOn, String name, String symbol, BigDecimal amount) {
    }

    /**
     * Money in and out, and trading. {@code trades} lists the orders (oldest first), capped for the email;
     * {@code tradeCount}, {@code bought}, {@code sold} and {@code realisedPl} cover them all.
     */
    public record Activity(BigDecimal paidIn, BigDecimal withdrawn, int tradeCount, BigDecimal bought,
                           BigDecimal sold, BigDecimal realisedPl, List<Trade> trades) {

        public boolean isEmpty() {
            return paidIn.signum() == 0 && withdrawn.signum() == 0 && tradeCount == 0;
        }
    }

    /** {@code value} is what the order cost or raised, in pounds; {@code realisedPl} is set on sells. */
    public record Trade(LocalDate date, String side, String name, String symbol, BigDecimal value,
                        BigDecimal realisedPl) {
    }

    /** Dividends expected between {@code from} and {@code to}, estimated from last year's payments. */
    public record Upcoming(LocalDate from, LocalDate to, BigDecimal total, List<Payment> payments) {
    }

    /**
     * The year review's extras. {@code thisYear} and {@code lastYear} compare the two years; {@code months}
     * has one row per month with a close or a dividend.
     *
     * @param yieldOnCost       dividends ÷ the cost of the holdings at the year's last close
     * @param expectedNextYear  this year's dividends, scaled to the shares held now
     */
    public record YearReview(int year, YearFigures thisYear, YearFigures lastYear, List<MonthRow> months,
                             MonthRow bestMonth, MonthRow worstMonth, Close high, Close low,
                             List<Payment> topPayers, BigDecimal yieldOnCost, BigDecimal expectedNextYear) {
    }

    /**
     * One year's headline figures. {@code valueChange} comes from snapshots (null without them); the rest come
     * from Trading 212's history.
     */
    public record YearFigures(Change valueChange, BigDecimal paidIn, BigDecimal dividends, BigDecimal realisedPl,
                              int trades) {
    }

    /** One month of the year: its last close, the change over it (net of money paid in) and its dividends. */
    public record MonthRow(YearMonth month, BigDecimal close, BigDecimal change, BigDecimal changePercent,
                           BigDecimal dividends) {
    }
}
