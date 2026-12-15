package app.folio.email;

import static app.folio.email.EmailFormat.DAY_MONTH;
import static app.folio.email.EmailFormat.LONG_DAY;
import static app.folio.email.EmailFormat.MONTH;
import static app.folio.email.EmailFormat.MONTH_YEAR;
import static app.folio.email.EmailFormat.MUTED;
import static app.folio.email.EmailFormat.SHORT_MONTH;
import static app.folio.email.EmailFormat.colour;
import static app.folio.email.EmailFormat.day;
import static app.folio.email.EmailFormat.hi;
import static app.folio.email.EmailFormat.pounds;
import static app.folio.email.EmailFormat.signedPercent;
import static app.folio.email.EmailFormat.signedPounds;
import static app.folio.email.EmailFormat.signedPoundsAndPercent;
import static app.folio.email.EmailWriter.cell;
import static app.folio.email.EmailWriter.cells;
import static app.folio.email.EmailWriter.coloured;
import static app.folio.email.EmailWriter.muted;
import static app.folio.email.EmailWriter.plain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;
import app.folio.email.DailySummaryRenderer.Email;
import app.folio.email.EmailWriter.Cell;
import app.folio.email.EmailWriter.Span;
import app.folio.email.PeriodSummary.Activity;
import app.folio.email.PeriodSummary.Change;
import app.folio.email.PeriodSummary.MonthRow;
import app.folio.email.PeriodSummary.Payment;
import app.folio.email.PeriodSummary.Trade;
import app.folio.email.PeriodSummary.Upcoming;
import app.folio.email.PeriodSummary.YearFigures;
import app.folio.email.PeriodSummary.YearReview;

/**
 * Turns a {@link PeriodSummary} into the weekly or monthly round-up, or the end-of-year review. They share a
 * layout: the value and the period's change first, then the market, holdings, dividends and activity; the
 * year review adds the year-on-year table and the month-by-month breakdown.
 */
final class RoundupRenderer {

    private static final String SMALL = "font-size:13px;color:" + MUTED + ";padding-top:8px";

    private RoundupRenderer() {
    }

    static Email render(PeriodSummary s, String name, String appUrl) {
        return render(s, name, appUrl, null);
    }

    /** {@code whatHappened} is the AI paragraph; null leaves it out. */
    static Email render(PeriodSummary s, String name, String appUrl, String whatHappened) {
        EmailWriter w = new EmailWriter();
        w.paragraph("font-size:15px", plain(greeting(s, name)));
        String quip = RoundupQuips.pick(s.kind(), s.period().end(), s.change().percent());
        if (quip != null) {
            w.paragraph("font-size:15px;font-style:italic;color:" + MUTED + ";padding-top:12px", plain(quip));
        }
        headline(w, s);
        w.whatHappened(whatHappened);
        if (s.year() == null) {
            markets(w, s);
            days(w, s);
            movers(w, s);
            dividends(w, s);
            activity(w, s.activity());
            upcoming(w, s);
        } else {
            YearReview y = s.year();
            yearOnYear(w, s, y);
            markets(w, s);
            months(w, y);
            movers(w, s);
            yearDividends(w, s, y);
            activityTotals(w, s.activity());
        }
        w.link(appUrl);
        return new Email(subject(s), w.text(), w.html());
    }

    /** "Weekly Portfolio Round-up for w/e 18 Dec", "Monthly Portfolio Round-up for November", "2026 Portfolio Review". */
    static String subject(PeriodSummary s) {
        String subject = switch (s.kind()) {
            case WEEKLY -> "Weekly Portfolio Round-up for w/e " + DAY_MONTH.format(s.period().end());
            case MONTHLY -> "Monthly Portfolio Round-up for " + MONTH.format(s.period().start());
            default -> s.period().start().getYear() + " Portfolio Review";
        };
        return s.complete() ? subject : subject + " (so far)";
    }

    static String greeting(PeriodSummary s, String name) {
        String what = switch (s.kind()) {
            case WEEKLY -> "weekly round-up for the week ending " + LONG_DAY.format(s.period().end());
            case MONTHLY -> "monthly round-up for " + MONTH_YEAR.format(s.period().start());
            default -> "review of " + s.period().start().getYear();
        };
        return hi(name) + ", here's your " + what + (s.complete() ? "." : ", so far.");
    }

    /** "this week", "this month", "this year" ("so far" when previewed early). */
    private static String periodWord(PeriodSummary s) {
        return switch (s.kind()) {
            case WEEKLY -> "week";
            case MONTHLY -> "month";
            default -> "year";
        };
    }

    private static void headline(EmailWriter w, PeriodSummary s) {
        w.line("font-size:32px;font-weight:600;padding-top:20px", plain(pounds(s.value(), 2)));
        Change c = s.change();
        if (c.amount() != null) {
            String since = c.sinceTrackingBegan() ? " since tracking began on " + day(c.from())
                    : " since " + day(c.from());
            w.line("font-size:16px;font-weight:600;color:" + colour(c.amount()),
                    coloured(signedPoundsAndPercent(c.amount(), c.percent()), colour(c.amount())),
                    muted(" this " + periodWord(s) + since));
        } else {
            w.line(SMALL, muted("Tracking began on " + day(s.asOf()) + ", so there's nothing to compare yet."));
        }
        List<Span> compare = new ArrayList<>();
        if (s.previous() != null && s.year() == null) {
            String label = s.kind() == EmailKind.WEEKLY ? "Last week" : MONTH.format(s.previous().to());
            compare.add(muted(label + ": "));
            compare.add(coloured(signedPoundsAndPercent(s.previous().amount(), s.previous().percent()),
                    colour(s.previous().amount())));
        }
        if (s.lastYear() != null) {
            compare.add(muted((compare.isEmpty() ? "" : " · ") + MONTH_YEAR.format(s.lastYear().to()) + ": "));
            compare.add(coloured(signedPoundsAndPercent(s.lastYear().amount(), s.lastYear().percent()),
                    colour(s.lastYear().amount())));
        }
        if (!compare.isEmpty()) {
            w.line("font-size:14px;padding-top:4px", compare.toArray(Span[]::new));
        }
        List<Span> facts = new ArrayList<>();
        if (s.totalGain() != null) {
            facts.add(muted("Total gain "));
            facts.add(coloured(signedPoundsAndPercent(s.totalGain(), s.totalGainPercent()), colour(s.totalGain())));
            facts.add(muted(" on " + pounds(s.netContributed(), 2) + " paid in"));
        }
        if (s.cash() != null) {
            facts.add(muted((facts.isEmpty() ? "" : " · ") + "Cash " + pounds(s.cash(), 2)));
        }
        if (!facts.isEmpty()) {
            w.line(SMALL, facts.toArray(Span[]::new));
        }
        w.gap();
    }

    private static void markets(EmailWriter w, PeriodSummary s) {
        BigDecimal mine = s.change().percent();
        if (mine == null || s.indices().isEmpty()) {
            return;
        }
        long beaten = s.indices().stream().filter(i -> lead(mine, i).signum() > 0).count();
        int n = s.indices().size();
        String headline = beaten == n ? (n == 1 ? "You beat it." : "You beat all " + n + ".")
                : beaten == 0 ? (n == 1 ? "It beat you." : "You didn't beat any of them.")
                : "You beat " + beaten + " of " + n + ".";
        List<List<Cell>> rows = new ArrayList<>();
        rows.add(cells(cell("Your portfolio"), cell(signedPercent(mine, 2), colour(mine)), cell("")));
        for (IndexMove i : s.indices()) {
            BigDecimal lead = lead(mine, i);
            String pts = lead.abs().toPlainString() + " pts";
            rows.add(cells(cell(i.label()), cell(signedPercent(i.changePercent(), 2), colour(i.changePercent())),
                    cell(lead.signum() > 0 ? "Beat it by " + pts : lead.signum() < 0 ? "Behind by " + pts : "Level",
                            colour(lead))));
        }
        w.table("Against the market", headline, rows);
    }

    private static BigDecimal lead(BigDecimal mine, IndexMove i) {
        return mine.setScale(2, RoundingMode.HALF_UP).subtract(i.changePercent().setScale(2, RoundingMode.HALF_UP));
    }

    private static void days(EmailWriter w, PeriodSummary s) {
        List<List<Cell>> rows = new ArrayList<>();
        if (s.bestDay() != null) {
            rows.add(cells(cell("Best: " + day(s.bestDay().date())),
                    cell(signedPoundsAndPercent(s.bestDay().amount(), s.bestDay().percent()),
                            colour(s.bestDay().amount()))));
        }
        if (s.worstDay() != null) {
            rows.add(cells(cell("Worst: " + day(s.worstDay().date())),
                    cell(signedPoundsAndPercent(s.worstDay().amount(), s.worstDay().percent()),
                            colour(s.worstDay().amount()))));
        }
        if (s.newHigh() != null) {
            rows.add(cells(cell("New high: " + day(s.newHigh().date())), cell(pounds(s.newHigh().value(), 2))));
        }
        w.table("Best and worst days", null, rows);
    }

    private static void movers(EmailWriter w, PeriodSummary s) {
        w.table("Top gainers", null, moverRows(s.gainers()));
        w.table("Top fallers", null, moverRows(s.losers()));
    }

    private static List<List<Cell>> moverRows(List<Mover> movers) {
        return movers.stream().map(m -> cells(cell(m.name() + (m.symbol() == null ? "" : " (" + m.symbol() + ")")),
                cell(signedPercent(m.changePercent(), 2), colour(m.changePercent())),
                cell(m.impact() == null ? "" : signedPounds(m.impact()), MUTED))).toList();
    }

    private static void dividends(EmailWriter w, PeriodSummary s) {
        if (s.dividends().payments().isEmpty()) {
            return;
        }
        w.table("Dividends received", pounds(s.dividends().total(), 2) + " in all", paymentRows(s.dividends().payments()));
    }

    private static List<List<Cell>> paymentRows(List<Payment> payments) {
        return payments.stream().map(p -> cells(cell(p.name()), cell(day(p.paidOn()), MUTED),
                cell(pounds(p.amount(), 2)))).toList();
    }

    private static void activity(EmailWriter w, Activity a) {
        if (a.isEmpty()) {
            return;
        }
        List<List<Cell>> rows = new ArrayList<>();
        if (a.paidIn().signum() > 0) {
            rows.add(cells(cell("Paid in"), cell(""), cell(pounds(a.paidIn(), 2))));
        }
        if (a.withdrawn().signum() > 0) {
            rows.add(cells(cell("Withdrawn"), cell(""), cell(pounds(a.withdrawn(), 2))));
        }
        for (Trade t : a.trades()) {
            String what = ("SELL".equals(t.side()) ? "Sold " : "Bought ") + t.name();
            String pl = t.realisedPl() == null ? "" : " (" + signedPounds(t.realisedPl()) + ")";
            rows.add(cells(cell(what), cell(day(t.date()), MUTED), cell(pounds(t.value(), 2) + pl,
                    t.realisedPl() == null ? null : colour(t.realisedPl()))));
        }
        if (a.tradeCount() > a.trades().size()) {
            rows.add(cells(cell("…and " + (a.tradeCount() - a.trades().size()) + " more trades", MUTED)));
        }
        w.table("Activity", null, rows);
    }

    private static void upcoming(EmailWriter w, PeriodSummary s) {
        Upcoming u = s.upcoming();
        if (u == null) {
            return;
        }
        String when = s.kind() == EmailKind.MONTHLY ? "in " + MONTH.format(u.from())
                : day(u.from()) + " to " + day(u.to());
        if (u.payments().isEmpty()) {
            w.paragraph(SMALL + ";padding-top:24px",
                    muted("No dividends expected " + when + ", going by last year's payments."));
            return;
        }
        w.table("Dividends expected " + when, "about " + pounds(u.total(), 2) + ", going by last year's payments",
                u.payments().stream().map(p -> cells(cell(p.name()), cell("around " + day(p.paidOn()), MUTED),
                        cell(pounds(p.amount(), 2)))).toList());
    }

    private static void yearOnYear(EmailWriter w, PeriodSummary s, YearReview y) {
        int year = y.year();
        YearFigures now = y.thisYear();
        YearFigures before = y.lastYear();
        List<List<Cell>> rows = new ArrayList<>();
        rows.add(cells(cell(""), cell(String.valueOf(year), MUTED), cell(String.valueOf(year - 1), MUTED)));
        rows.add(cells(cell("Investment return"), changeCell(now.valueChange()), changeCell(before.valueChange())));
        rows.add(cells(cell("Paid in"), cell(pounds(now.paidIn(), 2)), cell(pounds(before.paidIn(), 2))));
        rows.add(cells(cell("Dividends"), cell(pounds(now.dividends(), 2)), cell(pounds(before.dividends(), 2))));
        rows.add(cells(cell("Realised gains"), cell(signedPounds(now.realisedPl()), colour(now.realisedPl())),
                cell(signedPounds(before.realisedPl()), colour(before.realisedPl()))));
        rows.add(cells(cell("Trades"), cell(String.valueOf(now.trades())), cell(String.valueOf(before.trades()))));
        String note = now.valueChange() != null && now.valueChange().sinceTrackingBegan()
                ? "investment return since tracking began on " + day(now.valueChange().from()) : null;
        w.table(year + " against " + (year - 1), note, rows);
    }

    private static Cell changeCell(Change c) {
        return c == null || c.amount() == null ? cell("—", MUTED)
                : cell(signedPoundsAndPercent(c.amount(), c.percent()), colour(c.amount()));
    }

    private static void months(EmailWriter w, YearReview y) {
        List<List<Cell>> rows = new ArrayList<>();
        for (MonthRow m : y.months()) {
            rows.add(cells(cell(SHORT_MONTH.format(m.month())),
                    cell(m.close() == null ? "" : pounds(m.close(), 0)),
                    cell(m.changePercent() == null ? "" : signedPercent(m.changePercent(), 1), colour(m.change())),
                    cell(m.dividends() == null ? "" : pounds(m.dividends(), 2) + " div", MUTED)));
        }
        List<String> notes = new ArrayList<>();
        if (y.bestMonth() != null) {
            notes.add("best " + SHORT_MONTH.format(y.bestMonth().month()) + ", worst "
                    + SHORT_MONTH.format(y.worstMonth().month()));
        }
        if (y.high() != null && !y.high().date().equals(y.low().date())) {
            notes.add("high " + pounds(y.high().value(), 0) + " on " + day(y.high().date()) + ", low "
                    + pounds(y.low().value(), 0) + " on " + day(y.low().date()));
        }
        w.table("Month by month", notes.isEmpty() ? null : String.join("; ", notes), rows);
    }

    private static void yearDividends(EmailWriter w, PeriodSummary s, YearReview y) {
        if (!y.topPayers().isEmpty()) {
            String note = pounds(s.dividends().total(), 2) + " in all"
                    + (y.yieldOnCost() == null ? "" : ", " + y.yieldOnCost().toPlainString() + "% on cost");
            w.table("Top dividend payers", note, y.topPayers().stream()
                    .map(p -> cells(cell(p.name()), cell(pounds(p.amount(), 2)))).toList());
        }
        if (y.expectedNextYear() != null && y.expectedNextYear().signum() > 0) {
            w.paragraph(SMALL, muted("Going by this year's payments and what you hold now, expect about "
                    + pounds(y.expectedNextYear(), 0) + " in dividends in " + (y.year() + 1) + "."));
        }
    }

    private static void activityTotals(EmailWriter w, Activity a) {
        if (a.tradeCount() == 0) {
            return;
        }
        List<List<Cell>> rows = new ArrayList<>();
        rows.add(cells(cell("Bought"), cell(pounds(a.bought(), 2))));
        rows.add(cells(cell("Sold"), cell(pounds(a.sold(), 2))));
        rows.add(cells(cell("Realised gains"), cell(signedPounds(a.realisedPl()), colour(a.realisedPl()))));
        w.table("Trading", a.tradeCount() + (a.tradeCount() == 1 ? " trade" : " trades"), rows);
    }
}
