package app.folio.email;

import static app.folio.email.EmailFormat.AXIS;
import static app.folio.email.EmailFormat.BORDER;
import static app.folio.email.EmailFormat.DAY_MONTH;
import static app.folio.email.EmailFormat.DOWN;
import static app.folio.email.EmailFormat.FILING;
import static app.folio.email.EmailFormat.HIGHLIGHT;
import static app.folio.email.EmailFormat.LINK;
import static app.folio.email.EmailFormat.LONG_DAY;
import static app.folio.email.EmailFormat.MONTH;
import static app.folio.email.EmailFormat.MONTH_YEAR;
import static app.folio.email.EmailFormat.MUTED;
import static app.folio.email.EmailFormat.RULE;
import static app.folio.email.EmailFormat.SHORT_MONTH;
import static app.folio.email.EmailFormat.UP;
import static app.folio.email.EmailFormat.WHITE;
import static app.folio.email.EmailFormat.colour;
import static app.folio.email.EmailFormat.day;
import static app.folio.email.EmailFormat.esc;
import static app.folio.email.EmailFormat.hi;
import static app.folio.email.EmailFormat.pounds;
import static app.folio.email.EmailFormat.signedPercent;
import static app.folio.email.EmailFormat.signedPounds;
import static app.folio.email.EmailFormat.signedPoundsAndPercent;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;
import app.folio.email.DailySummaryRenderer.Email;
import app.folio.email.EmailWriter.Cell;
import app.folio.email.EmailWriter.Table;
import app.folio.email.PeriodSummary.Activity;
import app.folio.email.PeriodSummary.Change;
import app.folio.email.PeriodSummary.Close;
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

    private static final DateTimeFormatter SHORT_MONTH_YEAR = DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK);
    private static final DateTimeFormatter FULL_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK);

    /** Each side of a month's bar, its longest bar, and the whole with the centre line. */
    private static final int BAR_HALF = 60;
    private static final int BAR_LENGTH = 56;
    private static final int BAR_WIDTH = 2 * BAR_HALF + 1;
    /** The width of each year's column in the year-on-year table. */
    private static final int YEAR_COLUMN = 150;

    private RoundupRenderer() {
    }

    static Email render(PeriodSummary s, String name, String appUrl) {
        return render(s, name, appUrl, null);
    }

    /** {@code whatHappened} is the AI paragraph; null leaves it out. */
    static Email render(PeriodSummary s, String name, String appUrl, String whatHappened) {
        EmailWriter w = new EmailWriter(header(s));
        String quip = RoundupQuips.pick(s.kind(), s.period().end(), s.change().percent());
        w.greeting(greeting(s, name), quip);
        w.text(greeting(s, name) + "\n\n").text(quip == null ? "" : quip + "\n\n");
        headline(w, s);
        if (whatHappened != null) {
            w.text(EmailFormat.whatHappenedText(whatHappened) + "\n").whatHappened(whatHappened);
        }
        if (s.year() == null) {
            markets(w, s);
            days(w, s);
            w.text(moversText("Top gainers", s.gainers()) + moversText("Top fallers", s.losers()));
            w.movers(s.kind() == EmailKind.WEEKLY ? "This week" : "This month", s.gainers(), s.losers());
            dividends(w, s);
            activity(w, s.activity(), appUrl);
            upcoming(w, s);
        } else {
            YearReview y = s.year();
            yearOnYear(w, y);
            markets(w, s);
            months(w, y);
            w.text(moversText("Top gainers", s.gainers()) + moversText("Top fallers", s.losers()));
            w.movers(String.valueOf(y.year()), s.gainers(), s.losers());
            yearDividends(w, s, y);
            activityTotals(w, s.activity());
        }
        if (appUrl != null) {
            w.text("Open Folio: " + appUrl + "\n");
        }
        String kind = switch (s.kind()) {
            case WEEKLY -> "weekly round-up";
            case MONTHLY -> "monthly round-up";
            default -> "year in review";
        };
        w.footer(kind, appUrl);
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

    /** The period as the HTML header names it. */
    private static String header(PeriodSummary s) {
        return switch (s.kind()) {
            case WEEKLY -> "Weekly · " + (s.complete() ? "w/e " + day(s.period().end()) : "so far");
            case MONTHLY -> "Monthly · " + MONTH_YEAR.format(s.period().start());
            default -> "Yearly · " + s.period().start().getYear() + " in review";
        };
    }

    private static void headline(EmailWriter w, PeriodSummary s) {
        w.text(pounds(s.value(), 2) + "\n");
        StringBuilder lines = new StringBuilder();
        Change c = s.change();
        if (c.amount() != null) {
            String since = c.sinceTrackingBegan() ? "since tracking began on " + day(c.from())
                    : "since " + day(c.from());
            w.text(signedPoundsAndPercent(c.amount(), c.percent()) + " this " + periodWord(s) + " " + since + "\n");
            lines.append(EmailWriter.changeLine(c.amount(), c.percent(), "this " + periodWord(s), since));
        } else {
            String began = "Tracking began on " + day(s.asOf()) + ", so there's nothing to compare yet.";
            w.text(began + "\n");
            lines.append(EmailWriter.mutedLine(began));
        }
        List<String> compare = new ArrayList<>();
        List<String> compareText = new ArrayList<>();
        if (s.previous() != null && s.year() == null) {
            Change p = s.previous();
            String label = s.kind() == EmailKind.WEEKLY ? "Last week" : MONTH.format(p.to());
            compare.add(EmailWriter.comparison(label, p.amount(), p.percent()));
            compareText.add(label + ": " + signedPoundsAndPercent(p.amount(), p.percent()));
        }
        if (s.lastYear() != null) {
            Change l = s.lastYear();
            compare.add(EmailWriter.comparison(SHORT_MONTH_YEAR.format(l.to()), l.amount(), l.percent()));
            compareText.add(MONTH_YEAR.format(l.to()) + ": " + signedPoundsAndPercent(l.amount(), l.percent()));
        }
        if (!compareText.isEmpty()) {
            w.text(String.join(" · ", compareText) + "\n");
        }
        lines.append(EmailWriter.comparisonLine(compare));
        List<String> facts = new ArrayList<>();
        if (s.totalGain() != null) {
            facts.add("Total gain " + signedPoundsAndPercent(s.totalGain(), s.totalGainPercent()) + " on "
                    + pounds(s.netContributed(), 2) + " paid in");
        }
        if (s.cash() != null) {
            facts.add("Cash " + pounds(s.cash(), 2));
        }
        if (!facts.isEmpty()) {
            w.text(String.join(" · ", facts) + "\n");
        }
        w.text("\n");
        String label = s.year() == null ? "Portfolio value" : "Portfolio value · " + FULL_DAY.format(s.asOf());
        w.hero(label, s.value(), lines.toString(), s.totalGain(), s.totalGainPercent(), s.netContributed(), s.cash());
    }

    private static void markets(EmailWriter w, PeriodSummary s) {
        BigDecimal mine = s.change().percent();
        if (mine == null || s.indices().isEmpty()) {
            return;
        }
        long beaten = s.indices().stream().filter(i -> EmailWriter.lead(mine, i).signum() > 0).count();
        int n = s.indices().size();
        String headline = beaten == n ? (n == 1 ? "You beat it." : "You beat all " + n + ".")
                : beaten == 0 ? (n == 1 ? "It beat you." : "You didn't beat any of them.")
                : "You beat " + beaten + " of " + n + ".";
        List<String> rows = new ArrayList<>();
        rows.add("Your portfolio  " + signedPercent(mine, 2));
        for (IndexMove i : s.indices()) {
            BigDecimal lead = EmailWriter.lead(mine, i);
            String pts = lead.abs().toPlainString() + " pts";
            rows.add(i.label() + "  " + signedPercent(i.changePercent(), 2) + "  "
                    + (lead.signum() > 0 ? "Beat it by " + pts : lead.signum() < 0 ? "Behind by " + pts : "Level"));
        }
        w.text(sectionText("Against the market", headline, rows));
        String column = periodWord(s);
        w.markets(Character.toUpperCase(column.charAt(0)) + column.substring(1), headline, mine, s.indices());
    }

    /** A section of the text part: its title, any note, then an indented line per row. Empty without rows. */
    private static String sectionText(String title, String note, List<String> rows) {
        if (rows.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(title).append(note == null ? "" : " — " + note).append('\n');
        rows.forEach(r -> out.append("  ").append(r).append('\n'));
        return out.append('\n').toString();
    }

    private static void days(EmailWriter w, PeriodSummary s) {
        List<String> rows = new ArrayList<>();
        Table t = new Table();
        if (s.bestDay() != null) {
            rows.add("Best: " + day(s.bestDay().date()) + "  "
                    + signedPoundsAndPercent(s.bestDay().amount(), s.bestDay().percent()));
            dayRow(t, "Best", s.bestDay());
        }
        if (s.worstDay() != null) {
            rows.add("Worst: " + day(s.worstDay().date()) + "  "
                    + signedPoundsAndPercent(s.worstDay().amount(), s.worstDay().percent()));
            dayRow(t, "Worst", s.worstDay());
        }
        if (s.newHigh() != null) {
            rows.add("New high: " + day(s.newHigh().date()) + "  " + pounds(s.newHigh().value(), 2));
            t.row(dayLabel("New high"), Cell.of(day(s.newHigh().date())).style("padding-left:0;"),
                    Cell.number(pounds(s.newHigh().value(), 2)).bold(), Cell.number(""));
        }
        if (rows.isEmpty()) {
            return;
        }
        w.text(sectionText("Best and worst days", null, rows));
        w.panel("Best and worst days",
                EmailWriter.label(s.kind() == EmailKind.WEEKLY ? "This week" : MONTH.format(s.period().start())),
                t.html());
    }

    private static void dayRow(Table t, String label, PeriodSummary.DayMove d) {
        t.row(dayLabel(label), Cell.of(day(d.date())).style("padding-left:0;"),
                Cell.number(signedPounds(d.amount())).colour(colour(d.amount())),
                Cell.number(d.percent() == null ? "" : signedPercent(d.percent(), 2)).colour(colour(d.amount())));
    }

    private static Cell dayLabel(String label) {
        return Cell.lead("<span style=\"font-family:" + EmailWriter.MONO + ";font-size:11px;letter-spacing:0.06em;"
                + "text-transform:uppercase;white-space:nowrap;color:" + MUTED + "\">" + label + "</span>", 72);
    }

    private static String moversText(String title, List<Mover> movers) {
        return sectionText(title, null, movers.stream().map(m -> m.name()
                + (m.symbol() == null ? "" : " (" + m.symbol() + ")") + "  " + signedPercent(m.changePercent(), 2)
                + (m.impact() == null ? "" : "  " + signedPounds(m.impact()))).toList());
    }

    private static void dividends(EmailWriter w, PeriodSummary s) {
        List<Payment> payments = s.dividends().payments();
        if (payments.isEmpty()) {
            return;
        }
        w.text(sectionText("Dividends received", pounds(s.dividends().total(), 2) + " in all",
                payments.stream().map(p -> p.name() + "  " + day(p.paidOn()) + "  " + pounds(p.amount(), 2)).toList()));
        Table t = new Table();
        for (Payment p : payments) {
            t.row(Cell.of(p.name()), Cell.number(day(p.paidOn())).colour(MUTED),
                    Cell.number(pounds(p.amount(), 2)));
        }
        w.panel("Dividends received", EmailWriter.total(pounds(s.dividends().total(), 2), null), t.html());
    }

    private static void activity(EmailWriter w, Activity a, String appUrl) {
        if (a.isEmpty()) {
            return;
        }
        List<String> rows = new ArrayList<>();
        Table t = new Table();
        if (a.paidIn().signum() > 0) {
            rows.add("Paid in  " + pounds(a.paidIn(), 2));
            t.row(tag("IN", MUTED), Cell.of("Paid in"), Cell.number(""), Cell.number(pounds(a.paidIn(), 2)));
        }
        if (a.withdrawn().signum() > 0) {
            rows.add("Withdrawn  " + pounds(a.withdrawn(), 2));
            t.row(tag("OUT", MUTED), Cell.of("Withdrawn"), Cell.number(""), Cell.number(pounds(a.withdrawn(), 2)));
        }
        for (Trade trade : a.trades()) {
            boolean sell = "SELL".equals(trade.side());
            String pl = trade.realisedPl() == null ? "" : " (" + signedPounds(trade.realisedPl()) + ")";
            rows.add((sell ? "Sold " : "Bought ") + trade.name() + "  " + day(trade.date()) + "  "
                    + pounds(trade.value(), 2) + pl);
            String result = trade.realisedPl() == null ? "" : " <span style=\"font-family:" + EmailWriter.MONO
                    + ";font-size:12px;white-space:nowrap;color:" + colour(trade.realisedPl()) + "\">"
                    + esc(signedPounds(trade.realisedPl())) + "</span>";
            t.row(tag(sell ? "SELL" : "BUY", sell ? FILING : LINK), Cell.html(esc(trade.name()) + result),
                    Cell.number(day(trade.date())).colour(MUTED), Cell.number(pounds(trade.value(), 2)));
        }
        if (a.tradeCount() > a.trades().size()) {
            String more = "…and " + (a.tradeCount() - a.trades().size()) + " more trades";
            rows.add(more);
            t.footer(appUrl == null ? esc(more)
                            : "<a href=\"" + esc(appUrl) + "\" style=\"color:" + LINK + "\">" + esc(more) + "</a>",
                    null, "border-top:1px solid " + RULE + ";font-size:12px;color:" + MUTED);
        }
        w.text(sectionText("Activity", null, rows));
        List<String> notes = new ArrayList<>();
        if (a.tradeCount() > 0) {
            notes.add(trades(a.tradeCount()));
        }
        if (a.paidIn().signum() > 0) {
            notes.add(pounds(a.paidIn(), 2) + " paid in");
        }
        w.panel("Activity", notes.isEmpty() ? "" : EmailWriter.label(String.join(" · ", notes)), t.html());
    }

    private static Cell tag(String tag, String colour) {
        return Cell.lead("<span style=\"font-family:" + EmailWriter.MONO + ";font-size:11px;font-weight:600;color:"
                + colour + "\">" + tag + "</span>", 44);
    }

    private static String trades(int count) {
        return count + (count == 1 ? " trade" : " trades");
    }

    private static void upcoming(EmailWriter w, PeriodSummary s) {
        Upcoming u = s.upcoming();
        if (u == null) {
            return;
        }
        boolean monthly = s.kind() == EmailKind.MONTHLY;
        String when = monthly ? "in " + MONTH.format(u.from()) : day(u.from()) + " to " + day(u.to());
        if (u.payments().isEmpty()) {
            String none = "No dividends expected " + when + ", going by last year's payments.";
            w.text(none + "\n\n").note(none);
            return;
        }
        w.text(sectionText("Dividends expected " + when,
                "about " + pounds(u.total(), 2) + ", going by last year's payments",
                u.payments().stream()
                        .map(p -> p.name() + "  around " + day(p.paidOn()) + "  " + pounds(p.amount(), 2)).toList()));
        Table t = new Table();
        for (Payment p : u.payments()) {
            t.row(Cell.of(p.name()), Cell.number("~" + day(p.paidOn())).colour(MUTED),
                    Cell.number(pounds(p.amount(), 2)));
        }
        t.footer(esc("Estimated from last year's payments."), WHITE,
                "border-top:1px solid " + RULE + ";font-size:12px;color:" + MUTED);
        w.panel("Dividends expected · " + (monthly ? MONTH.format(u.from()) : range(u)),
                EmailWriter.total("~" + pounds(u.total(), 2), null), t.html());
    }

    /** "14–18 Dec", or "28 Dec – 1 Jan" across two months. */
    private static String range(Upcoming u) {
        return u.from().getMonth() == u.to().getMonth()
                ? u.from().getDayOfMonth() + "–" + DAY_MONTH.format(u.to())
                : DAY_MONTH.format(u.from()) + " – " + DAY_MONTH.format(u.to());
    }

    private static void yearOnYear(EmailWriter w, YearReview y) {
        int year = y.year();
        YearFigures now = y.thisYear();
        YearFigures before = y.lastYear();
        String note = now.valueChange() != null && now.valueChange().sinceTrackingBegan()
                ? "investment return since tracking began on " + day(now.valueChange().from()) : null;
        w.text(sectionText(year + " against " + (year - 1), note, List.of(
                year + "  " + (year - 1),
                "Investment return  " + changeText(now.valueChange()) + "  " + changeText(before.valueChange()),
                "Paid in  " + pounds(now.paidIn(), 2) + "  " + pounds(before.paidIn(), 2),
                "Dividends  " + pounds(now.dividends(), 2) + "  " + pounds(before.dividends(), 2),
                "Realised gains  " + signedPounds(now.realisedPl()) + "  " + signedPounds(before.realisedPl()),
                "Trades  " + now.trades() + "  " + before.trades())));
        Table t = new Table().header(Cell.of(""), Cell.number(String.valueOf(year)).width(YEAR_COLUMN),
                Cell.number(String.valueOf(year - 1)).width(YEAR_COLUMN));
        t.row(Cell.of("Investment return").bold(), changeCell(now.valueChange()).bold(),
                changeCell(before.valueChange()));
        t.row(Cell.of("Paid in"), Cell.number(pounds(now.paidIn(), 2)), Cell.number(pounds(before.paidIn(), 2)));
        t.row(Cell.of("Dividends"), Cell.number(pounds(now.dividends(), 2)),
                Cell.number(pounds(before.dividends(), 2)));
        t.row(Cell.of("Realised gains"), Cell.number(signedPounds(now.realisedPl())).colour(colour(now.realisedPl())),
                Cell.number(signedPounds(before.realisedPl())).colour(colour(before.realisedPl())));
        t.row(Cell.of("Trades"), Cell.number(String.valueOf(now.trades())),
                Cell.number(String.valueOf(before.trades())));
        if (note != null) {
            t.footer(esc(Character.toUpperCase(note.charAt(0)) + note.substring(1) + "."), WHITE,
                    "border-top:1px solid " + RULE + ";font-size:12px;color:" + MUTED);
        }
        w.panel(year + " against " + (year - 1), "", t.html());
    }

    /** The pounds, then the smaller percentage, which drops under them when there isn't room. */
    private static Cell changeCell(Change c) {
        if (c == null || c.amount() == null) {
            return Cell.number("—").colour(MUTED);
        }
        String percent = c.percent() == null ? "" : " <span style=\"font-size:12px;white-space:nowrap\">"
                + esc(signedPercent(c.percent(), 2)) + "</span>";
        return Cell.numberHtml("<span style=\"white-space:nowrap\">" + esc(signedPounds(c.amount())) + "</span>"
                + percent).colour(colour(c.amount())).style("white-space:normal;");
    }

    private static String changeText(Change c) {
        return c == null || c.amount() == null ? "—" : signedPoundsAndPercent(c.amount(), c.percent());
    }

    private static void months(EmailWriter w, YearReview y) {
        if (y.months().isEmpty()) {
            return;
        }
        BigDecimal largest = y.months().stream().map(MonthRow::changePercent).filter(Objects::nonNull)
                .map(p -> p.setScale(1, RoundingMode.HALF_UP).abs()).max(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);
        List<String> rows = new ArrayList<>();
        Table t = new Table().header(Cell.of("Month"), Cell.number("End value").width(90),
                Cell.number("Change").width(70), Cell.number("").width(BAR_WIDTH).css("f-bar"),
                Cell.number("Dividends").width(90));
        for (MonthRow m : y.months()) {
            String month = SHORT_MONTH.format(m.month());
            String close = m.close() == null ? "" : pounds(m.close(), 0);
            String change = m.changePercent() == null ? "" : signedPercent(m.changePercent(), 1);
            String dividends = m.dividends() == null ? "" : pounds(m.dividends(), 2) + " div";
            List<String> parts = new ArrayList<>(List.of(month, close, change, dividends));
            parts.removeIf(String::isEmpty);
            rows.add(String.join("  ", parts));
            Cell name = Cell.of(month).style("font-family:" + EmailWriter.MONO + ";");
            boolean standsOut = y.bestMonth() != null && (m.month().equals(y.bestMonth().month())
                    || m.month().equals(y.worstMonth().month()));
            t.row(standsOut ? name.bold() : name, Cell.number(close).width(90),
                    Cell.number(change).width(70).colour(colour(m.change())),
                    Cell.numberHtml(bar(m.changePercent(), largest)).width(BAR_WIDTH).css("f-bar"),
                    Cell.number(m.dividends() == null ? "—" : pounds(m.dividends(), 2)).width(90).colour(MUTED));
        }
        List<String> notes = new ArrayList<>();
        String bestAndWorst = "";
        if (y.bestMonth() != null) {
            String best = SHORT_MONTH.format(y.bestMonth().month());
            String worst = SHORT_MONTH.format(y.worstMonth().month());
            notes.add("best " + best + ", worst " + worst);
            bestAndWorst = EmailWriter.label("Best " + best + " · worst " + worst);
        }
        if (y.high() != null && !y.high().date().equals(y.low().date())) {
            notes.add("high " + pounds(y.high().value(), 0) + " on " + day(y.high().date()) + ", low "
                    + pounds(y.low().value(), 0) + " on " + day(y.low().date()));
            t.footer("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td>"
                    + extreme("High", y.high()) + "</td><td align=\"right\" style=\"padding-left:8px\">"
                    + extreme("Low", y.low()) + "</td></tr></table>", WHITE,
                    "border-top:1px solid " + BORDER + ";font-family:" + EmailWriter.MONO + ";font-size:12px");
        }
        w.text(sectionText("Month by month", notes.isEmpty() ? null : String.join("; ", notes), rows));
        w.panel("Month by month", bestAndWorst, t.html());
    }

    /** "HIGH £48,420 Thu 31 Dec". */
    private static String extreme(String label, Close close) {
        String muted = "<span style=\"color:" + MUTED + "\">";
        return muted + label.toUpperCase(Locale.UK) + "</span> " + esc(pounds(close.value(), 0)) + " " + "<span style=\"white-space:nowrap;color:"
                + MUTED + "\">" + esc(day(close.date())) + "</span>";
    }

    /**
     * A month's change as a bar from a centre line, rightwards for a gain and leftwards for a loss, in
     * proportion to the year's largest.
     */
    private static String bar(BigDecimal percent, BigDecimal largest) {
        BigDecimal change = percent == null ? BigDecimal.ZERO : percent.setScale(1, RoundingMode.HALF_UP);
        int length = change.signum() == 0 ? 0 : Math.max(2, change.abs().multiply(BigDecimal.valueOf(BAR_LENGTH))
                .divide(largest, 0, RoundingMode.HALF_UP).intValue());
        boolean gain = change.signum() > 0;
        boolean loss = change.signum() < 0;
        return "<table role=\"presentation\" align=\"right\" cellpadding=\"0\" cellspacing=\"0\"><tr>"
                + block(BAR_HALF - (loss ? length : 0), null) + (loss ? block(length, DOWN) : "") + block(1, AXIS)
                + (gain ? block(length, UP) : "") + block(BAR_HALF - (gain ? length : 0), null) + "</tr></table>";
    }

    private static String block(int width, String colour) {
        return "<td width=\"" + width + "\" height=\"8\""
                + (colour == null ? "" : " bgcolor=\"" + colour + "\"") + " style=\"width:" + width
                + "px;height:8px;font-size:0;line-height:0" + (colour == null ? "" : ";background:" + colour)
                + "\">&nbsp;</td>";
    }

    private static void yearDividends(EmailWriter w, PeriodSummary s, YearReview y) {
        BigDecimal expected = y.expectedNextYear() != null && y.expectedNextYear().signum() > 0
                ? y.expectedNextYear() : null;
        String sentence = expected == null ? null : "Going by this year's payments and what you hold now, expect about "
                + pounds(expected, 0) + " in dividends in " + (y.year() + 1) + ".";
        if (!y.topPayers().isEmpty()) {
            String yield = y.yieldOnCost() == null ? null : y.yieldOnCost().toPlainString() + "% on cost";
            String note = pounds(s.dividends().total(), 2) + " in all" + (yield == null ? "" : ", " + yield);
            w.text(sectionText("Top dividend payers", note,
                    y.topPayers().stream().map(p -> p.name() + "  " + pounds(p.amount(), 2)).toList()));
            Table t = new Table();
            y.topPayers().forEach(p -> t.row(Cell.of(p.name()), Cell.number(pounds(p.amount(), 2))));
            if (expected != null) {
                t.footer("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td>"
                        + esc("Expected in " + (y.year() + 1) + ", going by this year's payments and what you hold now")
                        + "</td><td align=\"right\" style=\"padding-left:16px;white-space:nowrap;font-family:"
                        + EmailWriter.MONO + ";font-weight:600\">" + esc("~" + pounds(expected, 0))
                        + "</td></tr></table>", HIGHLIGHT,
                        "padding:10px 16px;border-top:1px solid " + BORDER + ";font-size:13px");
            }
            w.panel("Top dividend payers", EmailWriter.total(pounds(s.dividends().total(), 2), yield), t.html());
        }
        if (sentence != null) {
            w.text(sentence + "\n\n");
            if (y.topPayers().isEmpty()) {
                w.note(sentence);
            }
        }
    }

    private static void activityTotals(EmailWriter w, Activity a) {
        if (a.tradeCount() == 0) {
            return;
        }
        w.text(sectionText("Trading", trades(a.tradeCount()), List.of("Bought  " + pounds(a.bought(), 2),
                "Sold  " + pounds(a.sold(), 2), "Realised gains  " + signedPounds(a.realisedPl()))));
        Table t = new Table();
        t.row(Cell.of("Bought"), Cell.number(pounds(a.bought(), 2)));
        t.row(Cell.of("Sold"), Cell.number(pounds(a.sold(), 2)));
        t.row(Cell.of("Realised gains"), Cell.number(signedPounds(a.realisedPl())).colour(colour(a.realisedPl())));
        w.panel("Trading", EmailWriter.label(trades(a.tradeCount())), t.html());
    }
}
