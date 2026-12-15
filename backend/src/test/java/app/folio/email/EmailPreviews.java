package app.folio.email;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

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

/**
 * Renders every email from fixed sample data, for looking at a layout or copy change without a backend,
 * database or SMTP: {@code ./gradlew renderEmails} writes {@code build/emails/<sample>.html} and {@code .txt},
 * plus an {@code index.html} linking them. The renderers read no clock (the quips are picked from the
 * summary's dates and "so far" from {@link PeriodSummary#complete()}), so the output is byte-identical on
 * every run. {@code npm run screenshots -- --emails} (in frontend/) shoots the HTML into docs/design/emails/.
 *
 * <p>There is no partial-total state: the value is Trading 212's own account total, not a sum of Folio's
 * prices. A holding with no price only drops out of the movers. A mover has no £ impact when Trading 212 gave
 * no value for it in pounds; with no deposits synced the total gain line is left out.
 */
public final class EmailPreviews {

    /** One rendered sample: {@code name} is its file name, {@code about} says what state it shows. */
    public record Sample(String name, EmailKind kind, String about, Email email) {
    }

    static final String NAME = "steve";
    static final String APP_URL = "https://folio.example";

    private EmailPreviews() {
    }

    /** Every sample, in the order the index lists them. Each {@link EmailKind} appears at least once. */
    public static List<Sample> samples() {
        return List.of(
                daily("daily", "An up day: beats 2 of 3 indices, gainers and fallers, one faller with no £ value, AI paragraph",
                        daily(), DAY_NEWS),
                daily("daily-stale", "A down day from an old snapshot, before deposits were synced (no total gain)",
                        dailyStale(), null),
                daily("daily-first", "The first snapshot: nothing to compare, so no change, quip or tables",
                        dailyFirst(), null),
                roundup("weekly", "A finished week with every section: dividends, trades (capped), upcoming dividends",
                        weekly(), WEEK_NEWS),
                roundup("weekly-so-far", "Previewed mid-week: \"so far\", nothing paid or traded, none expected",
                        weeklySoFar(), null),
                roundup("weekly-first", "Tracking began mid-week: the change is since tracking began; no news", weeklyFirst(),
                        EmailFormat.NOTHING_HAPPENED),
                roundup("monthly", "A down month, compared with the month before and a year earlier", monthly(), MONTH_NEWS),
                roundup("yearly", "The end-of-year review: year on year, month by month, top payers", yearly(), null));
    }

    /** Writes every sample into {@code args[0]} (default build/emails), replacing what was there. */
    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : "build/emails");
        if (Files.exists(out)) {
            try (Stream<Path> old = Files.walk(out)) {
                for (Path p : old.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
        Files.createDirectories(out);
        List<Sample> samples = samples();
        for (Sample s : samples) {
            Files.writeString(out.resolve(s.name() + ".html"), EmailLogo.embed(s.email().html()),
                    StandardCharsets.UTF_8);
            Files.writeString(out.resolve(s.name() + ".txt"), "Subject: " + s.email().subject() + "\n\n"
                    + s.email().text(), StandardCharsets.UTF_8);
        }
        Files.writeString(out.resolve("index.html"), index(samples), StandardCharsets.UTF_8);
        System.out.println("Rendered " + samples.size() + " emails to " + out.toAbsolutePath().normalize()
                + "/index.html");
    }

    static String index(List<Sample> samples) {
        StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
                .append("<title>Folio emails</title><style>body{font-family:system-ui,sans-serif;margin:24px;")
                .append("color:#1c1917}td{padding:4px 12px 4px 0;vertical-align:top}.about{color:#6b7280}")
                .append("</style></head><body><h1>Folio emails</h1>")
                .append("<p class=\"about\">Rendered from fixed sample data by <code>./gradlew renderEmails</code>.")
                .append("</p><table>");
        for (Sample s : samples) {
            html.append("<tr><td><a href=\"").append(s.name()).append(".html\">").append(s.name())
                    .append("</a></td><td><a href=\"").append(s.name()).append(".txt\">text</a></td><td>")
                    .append(EmailFormat.esc(s.email().subject())).append("<div class=\"about\">")
                    .append(EmailFormat.esc(s.about())).append("</div></td></tr>");
        }
        return html.append("</table></body></html>\n").toString();
    }

    private static final String DAY_NEWS = """
            Guidance and disposals led today.
            Rolls-Royce: Full-year profit is expected at the top of guidance after strong demand for engine servicing.
            BP: The start-up of a Gulf of Mexico project has been delayed.
            Unilever: The sale of a food brand has completed.""";
    private static final String WEEK_NEWS = """
            This week brought half-year results and a large contract.
            National Grid: Half-year results showed higher investment and an unchanged dividend policy.
            Rolls-Royce: A long-term engine maintenance contract has been won.
            BP: A new finance director has been appointed.""";
    private static final String MONTH_NEWS = """
            Results dominated this month.
            Scottish Mortgage: The valuations of its private companies fell.
            BP: The quarterly buyback has been cut.
            National Grid: A disposal has completed.""";

    private static Sample daily(String name, String about, DailySummary s, String whatHappened) {
        return new Sample(name, EmailKind.DAILY, about,
                DailySummaryRenderer.render(s, NAME, APP_URL, whatHappened));
    }

    private static Sample roundup(String name, String about, PeriodSummary s, String whatHappened) {
        return new Sample(name, s.kind(), about, RoundupRenderer.render(s, NAME, APP_URL, whatHappened));
    }

    // Dates: the daily is Monday 14 Dec 2026's close; the weekly covers 7–11 Dec, the monthly November.
    static final LocalDate FRI_4 = LocalDate.of(2026, 12, 4);
    static final LocalDate MON_7 = LocalDate.of(2026, 12, 7);
    static final LocalDate FRI_11 = LocalDate.of(2026, 12, 11);
    static final LocalDate MON_14 = LocalDate.of(2026, 12, 14);

    static DailySummary daily() {
        return new DailySummary(MON_14, FRI_11, false, d("48213.57"), d("412.30"), d("386.12"), d("0.81"),
                d("42500.00"), d("5713.57"), d("13.44"),
                List.of(mover("Rolls-Royce Holdings", "RR.L", "3.12", "98.40"),
                        mover("Scottish Mortgage", "SMT.L", "2.05", "61.20"),
                        mover("Vanguard FTSE Global All Cap", "VWRP.L", "0.94", "142.10")),
                List.of(mover("BP", "BP.L", "-1.84", "-40.20"), mover("Unilever", "ULVR.L", "-0.62", "-18.75"),
                        new Mover("Greencoat UK Wind", "UKW.L", d("-0.40"), null)),
                indices("0.35", "1.10", "-0.22"));
    }

    static DailySummary dailyStale() {
        return new DailySummary(MON_14, FRI_11.minusDays(1), true, d("47396.18"), d("412.30"), d("-1124.67"),
                d("-2.32"), null, null, null,
                List.of(mover("National Grid", "NG.L", "0.48", "9.12")),
                List.of(mover("Scottish Mortgage", "SMT.L", "-5.61", "-171.40"),
                        mover("iShares Core S&P 500", "CSP1.L", "-2.90", "-301.25"),
                        mover("Rolls-Royce Holdings", "RR.L", "-2.44", "-79.80")),
                indices("-1.05", "-0.80", "-2.71"));
    }

    static DailySummary dailyFirst() {
        return new DailySummary(MON_14, null, false, d("47827.45"), d("412.30"), null, null, null, null, null,
                List.of(), List.of(), List.of());
    }

    static PeriodSummary weekly() {
        return new PeriodSummary(EmailKind.WEEKLY, new Period(MON_7, FRI_11), true, FRI_11, d("47827.45"),
                d("412.30"), d("42500.00"), d("5327.45"), d("12.54"),
                new Change(FRI_4, FRI_11, d("612.40"), d("1.30"), false),
                new Change(FRI_4.minusWeeks(1), FRI_4, d("-204.10"), d("-0.43"), false), null,
                List.of(mover("Rolls-Royce Holdings", "RR.L", "6.84", "201.30"),
                        mover("Vanguard FTSE Global All Cap", "VWRP.L", "1.42", "214.60"),
                        mover("Legal & General", "LGEN.L", "1.10", "22.05")),
                List.of(mover("BP", "BP.L", "-3.20", "-71.15"), mover("Unilever", "ULVR.L", "-1.05", "-31.80")),
                indices("0.62", "1.95", "-0.40"),
                new DayMove(MON_7.plusDays(2), d("388.20"), d("0.82")),
                new DayMove(MON_7, d("-151.30"), d("-0.32")),
                new Close(MON_7.plusDays(3), d("47902.11")),
                new Dividends(d("120.62"), List.of(
                        new Payment(MON_7.plusDays(1), "Legal & General", "LGEN.L", d("84.12")),
                        new Payment(MON_7.plusDays(3), "National Grid", "NG.L", d("36.50")))),
                new Activity(d("500.00"), BigDecimal.ZERO, 7, d("1180.00"), d("670.00"), d("26.20"), List.of(
                        trade(MON_7, "BUY", "Vanguard FTSE Global All Cap", "VWRP.L", "300.00", null),
                        trade(MON_7, "BUY", "iShares Core S&P 500", "CSP1.L", "150.00", null),
                        trade(MON_7.plusDays(1), "SELL", "BP", "BP.L", "420.00", "38.60"),
                        trade(MON_7.plusDays(2), "BUY", "Rolls-Royce Holdings", "RR.L", "200.00", null),
                        trade(MON_7.plusDays(3), "SELL", "Scottish Mortgage", "SMT.L", "250.00", "-12.40"))),
                new Upcoming(MON_14, MON_14.plusDays(4), d("100.10"), List.of(
                        new Payment(MON_14.plusDays(3), "Unilever", "ULVR.L", d("41.20")),
                        new Payment(MON_14.plusDays(4), "HSBC Holdings", "HSBA.L", d("58.90")))),
                null);
    }

    static PeriodSummary weeklySoFar() {
        return new PeriodSummary(EmailKind.WEEKLY, new Period(MON_14, MON_14.plusDays(4)), false, MON_14,
                d("48213.57"), d("412.30"), d("42500.00"), d("5713.57"), d("13.44"),
                new Change(FRI_11, MON_14, d("386.12"), d("0.81"), false),
                new Change(FRI_4, FRI_11, d("612.40"), d("1.30"), false), null,
                List.of(mover("Rolls-Royce Holdings", "RR.L", "3.12", "98.40")),
                List.of(mover("BP", "BP.L", "-1.84", "-40.20")),
                indices("0.35", "1.10", "-0.22"), null, null, null, Dividends.NONE, noActivity(),
                new Upcoming(MON_14.plusDays(7), MON_14.plusDays(11), BigDecimal.ZERO, List.of()), null);
    }

    static PeriodSummary weeklyFirst() {
        LocalDate wed = MON_7.plusDays(2);
        return new PeriodSummary(EmailKind.WEEKLY, new Period(MON_7, FRI_11), true, FRI_11, d("47827.45"),
                d("412.30"), d("42500.00"), d("5327.45"), d("12.54"),
                new Change(wed, FRI_11, d("212.84"), d("0.45"), true), null, null,
                List.of(mover("Rolls-Royce Holdings", "RR.L", "2.10", "63.40")),
                List.of(mover("BP", "BP.L", "-1.40", "-31.10")), indices("0.30", "0.85", "-0.10"),
                new DayMove(wed.plusDays(1), d("165.70"), d("0.35")),
                new DayMove(FRI_11, d("47.14"), d("0.10")), null, Dividends.NONE, noActivity(),
                new Upcoming(MON_14, MON_14.plusDays(4), d("41.20"), List.of(
                        new Payment(MON_14.plusDays(3), "Unilever", "ULVR.L", d("41.20")))),
                null);
    }

    static PeriodSummary monthly() {
        LocalDate oct30 = LocalDate.of(2026, 10, 30);
        LocalDate nov30 = LocalDate.of(2026, 11, 30);
        return new PeriodSummary(EmailKind.MONTHLY, new Period(LocalDate.of(2026, 11, 1), nov30), true, nov30,
                d("46510.92"), d("288.75"), d("42000.00"), d("4510.92"), d("10.74"),
                new Change(oct30, nov30, d("-618.33"), d("-1.31"), false),
                new Change(LocalDate.of(2026, 9, 30), oct30, d("1204.55"), d("2.61"), false),
                new Change(LocalDate.of(2025, 10, 31), LocalDate.of(2025, 11, 28), d("402.10"), d("1.12"), false),
                List.of(mover("HSBC Holdings", "HSBA.L", "4.80", "96.30"),
                        mover("National Grid", "NG.L", "2.15", "40.85")),
                List.of(mover("Scottish Mortgage", "SMT.L", "-7.90", "-262.40"),
                        mover("iShares Core S&P 500", "CSP1.L", "-2.35", "-243.10"),
                        mover("Rolls-Royce Holdings", "RR.L", "-3.05", "-101.75")),
                indices("-0.95", "-1.60", "-2.10"),
                new DayMove(LocalDate.of(2026, 11, 11), d("402.75"), d("0.87")),
                new DayMove(LocalDate.of(2026, 11, 19), d("-688.20"), d("-1.47")), null,
                new Dividends(d("148.96"), List.of(
                        new Payment(LocalDate.of(2026, 11, 6), "Vodafone", "VOD.L", d("22.41")),
                        new Payment(LocalDate.of(2026, 11, 13), "BP", "BP.L", d("61.35")),
                        new Payment(LocalDate.of(2026, 11, 27), "Legal & General", "LGEN.L", d("65.20")))),
                new Activity(d("500.00"), d("200.00"), 2, d("500.00"), d("315.00"), d("47.80"), List.of(
                        trade(LocalDate.of(2026, 11, 3), "BUY", "Vanguard FTSE Global All Cap", "VWRP.L", "500.00",
                                null),
                        trade(LocalDate.of(2026, 11, 20), "SELL", "Unilever", "ULVR.L", "315.00", "47.80"))),
                new Upcoming(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), d("158.40"), List.of(
                        new Payment(LocalDate.of(2026, 12, 11), "Unilever", "ULVR.L", d("41.20")),
                        new Payment(LocalDate.of(2026, 12, 17), "HSBC Holdings", "HSBA.L", d("58.90")),
                        new Payment(LocalDate.of(2026, 12, 22), "Greencoat UK Wind", "UKW.L", d("58.30")))),
                null);
    }

    static PeriodSummary yearly() {
        LocalDate dec31 = LocalDate.of(2026, 12, 31);
        Change change = new Change(LocalDate.of(2025, 12, 31), dec31, d("4862.40"), d("12.06"), false);
        Change before = new Change(LocalDate.of(2024, 12, 31), LocalDate.of(2025, 12, 31), d("2210.00"),
                d("6.02"), false);
        String[][] months = {
                // month, close, change, change %, dividends
                {"1", "41320", "512.30", "1.26", null}, {"2", "42105", "285.10", "0.69", "84.10"},
                {"3", "41010", "-1595.40", "-3.74", "61.35"}, {"4", "42340", "830.25", "2.01", null},
                {"5", "43520", "680.90", "1.59", "148.20"}, {"6", "43890", "-130.15", "-0.30", "112.40"},
                {"7", "44960", "570.40", "1.30", null}, {"8", "45720", "260.80", "0.58", "130.85"},
                {"9", "46120", "-100.35", "-0.22", "152.30"}, {"10", "47130", "1204.55", "2.61", "58.30"},
                {"11", "46511", "-618.33", "-1.31", "148.96"}, {"12", "48420", "1462.98", "3.12", "287.84"}};
        List<MonthRow> rows = Stream.of(months).map(m -> new MonthRow(YearMonth.of(2026, Integer.parseInt(m[0])),
                d(m[1]), d(m[2]), d(m[3]), m[4] == null ? null : d(m[4]))).toList();
        YearReview y = new YearReview(2026,
                new YearFigures(change, d("6000.00"), d("1184.30"), d("412.60"), 38),
                new YearFigures(before, d("7500.00"), d("902.15"), d("120.00"), 25),
                rows, rows.get(11), rows.get(2),
                new Close(dec31, d("48420.00")), new Close(LocalDate.of(2026, 1, 13), d("40210.00")),
                List.of(new Payment(LocalDate.of(2026, 12, 4), "Legal & General", "LGEN.L", d("296.40")),
                        new Payment(LocalDate.of(2026, 12, 4), "HSBC Holdings", "HSBA.L", d("231.20")),
                        new Payment(LocalDate.of(2026, 12, 4), "BP", "BP.L", d("214.55")),
                        new Payment(LocalDate.of(2026, 12, 4), "National Grid", "NG.L", d("176.15")),
                        new Payment(LocalDate.of(2026, 12, 4), "Unilever", "ULVR.L", d("164.80"))),
                d("2.81"), d("1260.00"));
        return new PeriodSummary(EmailKind.YEARLY, new Period(LocalDate.of(2026, 1, 1), dec31), true, dec31,
                d("48420.00"), d("412.30"), d("42500.00"), d("5920.00"), d("13.93"), change, before, null,
                List.of(mover("Rolls-Royce Holdings", "RR.L", "48.20", "1210.40"),
                        mover("HSBC Holdings", "HSBA.L", "22.75", "455.10"),
                        mover("Vanguard FTSE Global All Cap", "VWRP.L", "11.40", "1690.25")),
                List.of(mover("Scottish Mortgage", "SMT.L", "-14.60", "-512.30"),
                        mover("BP", "BP.L", "-9.85", "-228.40")),
                indices("9.80", "4.25", "16.10"), null, null, null,
                new Dividends(d("1184.30"), List.of()),
                new Activity(d("6000.00"), BigDecimal.ZERO, 38, d("9840.00"), d("4120.00"), d("412.60"), List.of()),
                null, y);
    }

    private static Mover mover(String name, String symbol, String percent, String impact) {
        return new Mover(name, symbol, d(percent), d(impact));
    }

    private static List<IndexMove> indices(String ftse100, String ftse250, String sp500) {
        return List.of(new IndexMove("FTSE 100", d(ftse100)), new IndexMove("FTSE 250", d(ftse250)),
                new IndexMove("S&P 500", d(sp500)));
    }

    private static Trade trade(LocalDate date, String side, String name, String symbol, String value, String pl) {
        return new Trade(date, side, name, symbol, d(value), pl == null ? null : d(pl));
    }

    private static Activity noActivity() {
        return new Activity(BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                List.of());
    }

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }
}
