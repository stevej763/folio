package app.folio.email;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.calendar.TradingCalendar;
import app.folio.email.DailySummary.Mover;
import app.folio.email.EmailKind.Period;
import app.folio.email.PeriodSummary.Change;
import app.folio.email.PeriodSummary.Close;
import app.folio.email.PeriodSummary.DayMove;
import app.folio.email.PeriodSummary.Dividends;
import app.folio.email.PeriodSummary.MonthRow;
import app.folio.email.PeriodSummary.Payment;
import app.folio.email.PeriodSummary.Upcoming;
import app.folio.email.PeriodSummary.YearFigures;
import app.folio.email.PeriodSummary.YearReview;
import app.folio.history.PortfolioHistoryService;
import app.folio.history.PortfolioHistoryService.Point;

/**
 * Builds the weekly, monthly and yearly round-ups. Values come from the nightly snapshots at trading-day closes
 * (as the daily email's do), so a period runs from the last close before it to its own last close. Snapshots
 * only go back to when tracking began: a period that starts earlier is measured from the first snapshot and
 * says so. Dividends, deposits and trades come from Trading 212's history, which goes back further.
 */
@Service
public class PeriodSummaryService {

    /** How many dividend payers the year review lists. */
    static final int TOP_PAYERS = 5;

    private final JdbcTemplate jdbc;
    private final PortfolioHistoryService history;
    private final SnapshotComparisons compare;
    private final BrokerActivityService activity;
    private final TradingCalendar calendar;

    public PeriodSummaryService(JdbcTemplate jdbc, PortfolioHistoryService history, SnapshotComparisons compare,
                                BrokerActivityService activity, TradingCalendar calendar) {
        this.jdbc = jdbc;
        this.history = history;
        this.compare = compare;
        this.activity = activity;
        this.calendar = calendar;
    }

    /**
     * The round-up of {@code kind} to send on {@code today} (a London date); empty when the period has no
     * trading-day snapshot before today.
     */
    public Optional<PeriodSummary> summary(EmailKind kind, LocalDate today) {
        if (kind == EmailKind.DAILY) {
            throw new IllegalArgumentException("The daily email has its own summary");
        }
        Period period = kind.period(today);
        LocalDate last = min(period.end(), today.minusDays(1));
        LocalDate first = jdbc.queryForObject("select min(as_of) from portfolio_snapshot", LocalDate.class);
        if (first == null || first.isAfter(last)) {
            return Optional.empty();
        }
        // All closes from a fortnight before the period before (for its baseline) to the end of this one.
        LocalDate from = kind.previous(period).start().minusDays(14);
        Closes closes = closes(from.isBefore(first) ? first : from, last);
        Point end = closes.lastOnOrBefore(last);
        if (end == null || end.date().isBefore(period.start())) {
            return Optional.empty();
        }

        Change change = closes.change(period.start(), end.date());
        Period previousPeriod = kind.previous(period);
        Point previousEnd = closes.lastOnOrBefore(previousPeriod.end());
        Change previous = previousEnd == null || previousEnd.date().isBefore(previousPeriod.start()) ? null
                : closes.change(previousPeriod.start(), previousEnd.date());
        if (previous != null && previous.amount() == null) {
            previous = null;
        }
        Change lastYear = kind == EmailKind.MONTHLY ? sameMonthLastYear(period) : null;

        BigDecimal netContributed = end.netContributed();
        BigDecimal totalGain = end.value() == null || netContributed == null ? null
                : end.value().subtract(netContributed);

        LocalDate baseline = change.from();
        List<Mover> movers = baseline.equals(end.date()) ? List.of() : compare.movers(baseline, end.date());
        List<Point> inPeriod = closes.between(period.start(), end.date());
        List<DayMove> days = closes.dayMoves(period.start(), end.date());
        DayMove best = days.stream().filter(d -> d.amount().signum() > 0)
                .max(Comparator.comparing(DayMove::amount)).orElse(null);
        DayMove worst = days.stream().filter(d -> d.amount().signum() < 0)
                .min(Comparator.comparing(DayMove::amount)).orElse(null);

        Dividends dividends = activity.dividends(period.start(), period.end());
        Upcoming upcoming = switch (kind) {
            case WEEKLY -> activity.expected(period.end().plusDays(1), period.end().plusDays(7));
            case MONTHLY -> {
                YearMonth next = YearMonth.from(period.start()).plusMonths(1);
                yield activity.expected(next.atDay(1), next.atEndOfMonth());
            }
            default -> null;
        };
        YearReview year = kind == EmailKind.YEARLY
                ? yearReview(period, change, previous, dividends, closes, end) : null;

        return Optional.of(new PeriodSummary(kind, period, period.completeBy(today), end.date(), end.value(),
                end.cash(), netContributed, totalGain, SnapshotComparisons.percent(totalGain, netContributed),
                change, previous, lastYear, SnapshotComparisons.gainers(movers), SnapshotComparisons.losers(movers),
                baseline.equals(end.date()) ? List.of() : compare.indices(baseline, end.date(), false), best, worst,
                newHigh(inPeriod, period.start()), dividends, activity.activity(period.start(), period.end()),
                upcoming, year));
    }

    private YearReview yearReview(Period period, Change change, Change previous, Dividends dividends,
                                  Closes closes, Point end) {
        Period lastYearPeriod = EmailKind.YEARLY.previous(period);
        var thisActivity = activity.activity(period.start(), period.end());
        var lastActivity = activity.activity(lastYearPeriod.start(), lastYearPeriod.end());
        Dividends lastDividends = activity.dividends(lastYearPeriod.start(), lastYearPeriod.end());
        YearFigures thisYear = new YearFigures(change, thisActivity.paidIn().subtract(thisActivity.withdrawn()),
                dividends.total(), thisActivity.realisedPl(), thisActivity.tradeCount());
        YearFigures lastYear = new YearFigures(previous, lastActivity.paidIn().subtract(lastActivity.withdrawn()),
                lastDividends.total(), lastActivity.realisedPl(), lastActivity.tradeCount());

        // Months with a close or a dividend, oldest first.
        Map<YearMonth, BigDecimal> dividendsByMonth = new LinkedHashMap<>();
        for (Payment p : dividends.payments()) {
            if (p.amount() != null) {
                dividendsByMonth.merge(YearMonth.from(p.paidOn()), p.amount(), BigDecimal::add);
            }
        }
        List<MonthRow> months = new ArrayList<>();
        for (YearMonth m = YearMonth.from(period.start()); !m.isAfter(YearMonth.from(end.date())); m = m.plusMonths(1)) {
            Point close = closes.lastOnOrBefore(m.atEndOfMonth());
            boolean hasClose = close != null && !close.date().isBefore(m.atDay(1));
            Change c = hasClose ? closes.change(m.atDay(1), close.date()) : null;
            BigDecimal paid = dividendsByMonth.get(m);
            if (hasClose || paid != null) {
                months.add(new MonthRow(m, hasClose ? close.value() : null,
                        c == null || c.sinceTrackingBegan() ? null : c.amount(),
                        c == null || c.sinceTrackingBegan() ? null : c.percent(), paid));
            }
        }
        List<MonthRow> withChange = months.stream().filter(r -> r.changePercent() != null).toList();
        MonthRow bestMonth = withChange.size() < 2 ? null
                : withChange.stream().max(Comparator.comparing(MonthRow::changePercent)).orElse(null);
        MonthRow worstMonth = withChange.size() < 2 ? null
                : withChange.stream().min(Comparator.comparing(MonthRow::changePercent)).orElse(null);

        List<Point> inYear = closes.between(period.start(), end.date()).stream().filter(p -> p.value() != null)
                .toList();
        Close high = inYear.stream().max(Comparator.comparing(Point::value)).map(p -> new Close(p.date(), p.value()))
                .orElse(null);
        Close low = inYear.stream().min(Comparator.comparing(Point::value)).map(p -> new Close(p.date(), p.value()))
                .orElse(null);

        Map<String, Payment> byPayer = new LinkedHashMap<>();
        for (Payment p : dividends.payments()) {
            if (p.amount() != null) {
                byPayer.merge(p.name(), p, (a, b) -> new Payment(b.paidOn(), a.name(), a.symbol(),
                        a.amount().add(b.amount())));
            }
        }
        List<Payment> topPayers = byPayer.values().stream().sorted(Comparator.comparing(Payment::amount).reversed())
                .limit(TOP_PAYERS).toList();
        BigDecimal yieldOnCost = SnapshotComparisons.percent(dividends.total(), end.investedCost());
        BigDecimal expectedNextYear = activity.expected(period.start().plusYears(1), period.end().plusYears(1)).total();

        return new YearReview(period.start().getYear(), thisYear, lastYear, months, bestMonth, worstMonth, high, low,
                topPayers, dividends.total().signum() == 0 ? null : yieldOnCost, expectedNextYear);
    }

    /** The same month a year earlier, when there are snapshots from before it began; else null. */
    private Change sameMonthLastYear(Period period) {
        YearMonth m = YearMonth.from(period.start()).minusYears(1);
        Closes closes = closes(m.atDay(1).minusDays(14), m.atEndOfMonth());
        Point end = closes.lastOnOrBefore(m.atEndOfMonth());
        if (end == null || end.date().isBefore(m.atDay(1))) {
            return null;
        }
        Change c = closes.change(m.atDay(1), end.date());
        return c.sinceTrackingBegan() || c.amount() == null ? null : c;
    }

    /** The period's highest close, if no close before the period (since tracking began) was as high. */
    private Close newHigh(List<Point> inPeriod, LocalDate start) {
        Point top = inPeriod.stream().filter(p -> p.value() != null).max(Comparator.comparing(Point::value))
                .orElse(null);
        if (top == null) {
            return null;
        }
        BigDecimal before = history.history(null, start.minusDays(1)).stream().map(Point::value)
                .filter(v -> v != null).max(Comparator.naturalOrder()).orElse(null);
        return before == null || top.value().compareTo(before) <= 0 ? null : new Close(top.date(), top.value());
    }

    private Closes closes(LocalDate from, LocalDate to) {
        Predicate<LocalDate> trading = calendar.tradingDays(from, to);
        return new Closes(history.history(from, to).stream().filter(p -> trading.test(p.date())).toList());
    }

    /** Trading-day closes in date order. */
    private record Closes(List<Point> points) {

        Point lastOnOrBefore(LocalDate day) {
            Point found = null;
            for (Point p : points) {
                if (p.date().isAfter(day)) {
                    break;
                }
                found = p;
            }
            return found;
        }

        List<Point> between(LocalDate from, LocalDate to) {
            return points.stream().filter(p -> !p.date().isBefore(from) && !p.date().isAfter(to)).toList();
        }

        /**
         * From the last close before {@code start} (or the first one from it, when tracking began later) to the
         * close on {@code to}, net of money paid in.
         */
        Change change(LocalDate start, LocalDate to) {
            Point end = lastOnOrBefore(to);
            Point base = lastOnOrBefore(start.minusDays(1));
            boolean sinceTracking = base == null;
            if (sinceTracking) {
                base = between(start, to).stream().findFirst().orElse(end);
            }
            // A single close (tracking began on the period's last day) has nothing to compare.
            BigDecimal amount = base == end ? null : net(base, end);
            return new Change(base.date(), end.date(), amount, percentOf(amount, base), sinceTracking);
        }

        /** Each trading day's change from the close before, for the closes from {@code start} to {@code to}. */
        List<DayMove> dayMoves(LocalDate start, LocalDate to) {
            List<DayMove> out = new ArrayList<>();
            Point prev = lastOnOrBefore(start.minusDays(1));
            for (Point p : between(start, to)) {
                BigDecimal amount = prev == null ? null : net(prev, p);
                if (amount != null) {
                    out.add(new DayMove(p.date(), amount, percentOf(amount, prev)));
                }
                prev = p;
            }
            return out;
        }

        private static BigDecimal net(Point from, Point to) {
            if (from.value() == null || to.value() == null) {
                return null;
            }
            BigDecimal paidIn = from.netContributed() == null || to.netContributed() == null ? BigDecimal.ZERO
                    : to.netContributed().subtract(from.netContributed());
            return to.value().subtract(from.value()).subtract(paidIn);
        }

        private static BigDecimal percentOf(BigDecimal amount, Point base) {
            return base == null ? null : SnapshotComparisons.percent(amount, base.value());
        }
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }
}
