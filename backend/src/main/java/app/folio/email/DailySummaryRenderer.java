package app.folio.email;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.springframework.web.util.HtmlUtils;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;

/**
 * Turns a {@link DailySummary} into an email: a subject, a plain-text part and an HTML part. The HTML is a
 * table with inline styles, which is what email clients render reliably. No template engine: it is short
 * and fixed.
 */
public final class DailySummaryRenderer {

    public record Email(String subject, String text, String html) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK);
    private static final DateTimeFormatter SUBJECT_DAY = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK);
    private static final String GREEN = "#1a7f37";
    private static final String RED = "#c62828";
    private static final String MUTED = "#6b7280";

    private DailySummaryRenderer() {
    }

    /** {@code name} is who the greeting is for (the login name); null or blank leaves it as plain "Hi". */
    public static Email render(DailySummary s, String name, String appUrl) {
        return new Email(subject(s), text(s, name, appUrl), html(s, name, appUrl));
    }

    /** "Hi Steve, here's your daily portfolio update for Friday 11 Dec." */
    static String greeting(DailySummary s, String name) {
        String who = name == null || name.isBlank() ? ""
                : " " + Character.toUpperCase(name.strip().charAt(0)) + name.strip().substring(1);
        return "Hi" + who + ", here's your daily portfolio update for " + SUBJECT_DAY.format(s.asOf()) + ".";
    }

    /** Named for the day of the close the figures are from, e.g. Friday's on a Monday morning. */
    static String subject(DailySummary s) {
        return "Daily Portfolio Update for " + SUBJECT_DAY.format(s.asOf());
    }

    private static String text(DailySummary s, String name, String appUrl) {
        StringBuilder out = new StringBuilder();
        out.append(greeting(s, name)).append("\n\n");
        String quip = DailyQuips.pick(s.asOf(), s.dayChangePercent());
        if (quip != null) {
            out.append(quip).append("\n\n");
        }
        if (s.stale()) {
            out.append("No newer snapshot was taken, so these are the latest figures.\n\n");
        }
        out.append("Value: ").append(pounds(s.value(), 2)).append('\n');
        if (s.dayChange() != null) {
            out.append("Change since ").append(day(s.baseline())).append(": ").append(signedPounds(s.dayChange()));
            if (s.dayChangePercent() != null) {
                out.append(" (").append(signedPercent(s.dayChangePercent(), 2)).append(')');
            }
            out.append('\n');
        }
        if (s.totalGain() != null) {
            out.append("Total gain: ").append(signedPounds(s.totalGain()));
            if (s.totalGainPercent() != null) {
                out.append(" (").append(signedPercent(s.totalGainPercent(), 2)).append(')');
            }
            out.append(" on ").append(pounds(s.netContributed(), 2)).append(" paid in\n");
        }
        if (s.cash() != null) {
            out.append("Cash: ").append(pounds(s.cash(), 2)).append('\n');
        }
        textMarkets(out, s);
        textMovers(out, "Top gainers", s.gainers());
        textMovers(out, "Top fallers", s.losers());
        if (appUrl != null) {
            out.append("\nOpen Folio: ").append(appUrl).append('\n');
        }
        return out.toString();
    }

    /** "You beat 2 of 3.", or null when there's nothing to compare. */
    static String marketsHeadline(DailySummary s) {
        if (s.dayChangePercent() == null || s.indices().isEmpty()) {
            return null;
        }
        long beaten = s.indices().stream().filter(i -> lead(s, i).signum() > 0).count();
        int n = s.indices().size();
        if (beaten == n) {
            return n == 1 ? "You beat it." : "You beat all " + n + ".";
        }
        if (beaten == 0) {
            return n == 1 ? "It beat you." : "You didn't beat any of them.";
        }
        return "You beat " + beaten + " of " + n + ".";
    }

    /** How far the portfolio was ahead of the index, in percentage points, as both are shown (2 dp). */
    private static BigDecimal lead(DailySummary s, IndexMove i) {
        return s.dayChangePercent().setScale(2, RoundingMode.HALF_UP)
                .subtract(i.changePercent().setScale(2, RoundingMode.HALF_UP));
    }

    /** "Beat it by 0.69 pts", "Behind by 0.41 pts" or "Level". */
    static String verdict(DailySummary s, IndexMove i) {
        BigDecimal lead = lead(s, i);
        String pts = lead.abs().toPlainString() + " pts";
        return lead.signum() > 0 ? "Beat it by " + pts : lead.signum() < 0 ? "Behind by " + pts : "Level";
    }

    private static void textMarkets(StringBuilder out, DailySummary s) {
        String headline = marketsHeadline(s);
        if (headline == null) {
            return;
        }
        out.append("\nAgainst the market: ").append(headline).append('\n');
        for (IndexMove i : s.indices()) {
            out.append("  ").append(i.label()).append("  ").append(signedPercent(i.changePercent(), 2))
                    .append(", ").append(verdict(s, i).toLowerCase(Locale.UK)).append('\n');
        }
    }

    private static void textMovers(StringBuilder out, String heading, List<Mover> movers) {
        if (movers.isEmpty()) {
            return;
        }
        out.append('\n').append(heading).append('\n');
        for (Mover m : movers) {
            out.append("  ").append(m.name());
            if (m.symbol() != null) {
                out.append(" (").append(m.symbol()).append(')');
            }
            out.append("  ").append(signedPercent(m.changePercent(), 2));
            if (m.impact() != null) {
                out.append(", ").append(signedPounds(m.impact()));
            }
            out.append('\n');
        }
    }

    private static String html(DailySummary s, String name, String appUrl) {
        StringBuilder out = new StringBuilder();
        out.append("<!DOCTYPE html><html><body style=\"margin:0;padding:24px;background:#f5f5f4;")
                .append("font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;")
                .append("color:#1c1917\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"max-width:520px;margin:0 auto;background:#ffffff;border-radius:8px;padding:24px\">");
        row(out, "<div style=\"font-size:15px\">" + esc(greeting(s, name)) + "</div>");
        String quip = DailyQuips.pick(s.asOf(), s.dayChangePercent());
        if (quip != null) {
            row(out, "<div style=\"font-size:15px;font-style:italic;color:" + MUTED + ";padding-top:12px\">"
                    + esc(quip) + "</div>");
        }
        if (s.stale()) {
            row(out, "<div style=\"font-size:13px;color:" + RED + ";padding-top:12px\">No newer snapshot was "
                    + "taken, so these are the latest figures.</div>");
        }
        row(out, "<div style=\"font-size:32px;font-weight:600;padding-top:20px\">" + esc(pounds(s.value(), 2))
                + "</div>");
        if (s.dayChange() != null) {
            String pct = s.dayChangePercent() == null ? "" : " (" + signedPercent(s.dayChangePercent(), 2) + ")";
            row(out, "<div style=\"font-size:16px;font-weight:600;color:" + colour(s.dayChange()) + "\">"
                    + esc(signedPounds(s.dayChange()) + pct) + " <span style=\"font-weight:400;color:" + MUTED
                    + "\">since " + esc(day(s.baseline())) + "</span></div>");
        }
        StringBuilder facts = new StringBuilder();
        if (s.totalGain() != null) {
            String pct = s.totalGainPercent() == null ? "" : " (" + signedPercent(s.totalGainPercent(), 2) + ")";
            facts.append("Total gain <span style=\"color:").append(colour(s.totalGain())).append("\">")
                    .append(esc(signedPounds(s.totalGain()) + pct)).append("</span> on ")
                    .append(esc(pounds(s.netContributed(), 2))).append(" paid in");
        }
        if (s.cash() != null) {
            facts.append(facts.isEmpty() ? "" : " &middot; ").append("Cash ").append(esc(pounds(s.cash(), 2)));
        }
        if (!facts.isEmpty()) {
            row(out, "<div style=\"font-size:13px;color:" + MUTED + ";padding-top:8px\">" + facts + "</div>");
        }
        htmlMarkets(out, s);
        htmlMovers(out, "Top gainers", s.gainers());
        htmlMovers(out, "Top fallers", s.losers());
        if (appUrl != null) {
            row(out, "<div style=\"padding-top:24px\"><a href=\"" + esc(appUrl) + "\" style=\"color:#2563eb\">"
                    + "Open Folio</a></div>");
        }
        out.append("</table></body></html>");
        return out.toString();
    }

    private static void htmlMarkets(StringBuilder out, DailySummary s) {
        String headline = marketsHeadline(s);
        if (headline == null) {
            return;
        }
        StringBuilder table = new StringBuilder("<div style=\"font-size:13px;font-weight:600;padding-top:24px;")
                .append("padding-bottom:4px\">Against the market <span style=\"font-weight:400;color:")
                .append(MUTED).append("\">").append(esc(headline)).append("</span></div>")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"font-size:14px\">");
        for (IndexMove i : s.indices()) {
            table.append("<tr><td style=\"padding:4px 0;border-top:1px solid #e7e5e4\">").append(esc(i.label()))
                    .append("</td><td align=\"right\" style=\"padding:4px 0;border-top:1px solid #e7e5e4;color:")
                    .append(colour(i.changePercent())).append("\">")
                    .append(esc(signedPercent(i.changePercent(), 2)))
                    .append("</td><td align=\"right\" style=\"padding:4px 0 4px 12px;border-top:1px solid #e7e5e4;")
                    .append("color:").append(colour(lead(s, i))).append("\">").append(esc(verdict(s, i)))
                    .append("</td></tr>");
        }
        row(out, table.append("</table>").toString());
    }

    private static void htmlMovers(StringBuilder out, String heading, List<Mover> movers) {
        if (movers.isEmpty()) {
            return;
        }
        StringBuilder table = new StringBuilder("<div style=\"font-size:13px;font-weight:600;padding-top:24px;")
                .append("padding-bottom:4px\">").append(esc(heading)).append("</div>")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"font-size:14px\">");
        for (Mover m : movers) {
            table.append("<tr><td style=\"padding:4px 0;border-top:1px solid #e7e5e4\">").append(esc(m.name()));
            if (m.symbol() != null) {
                table.append(" <span style=\"color:").append(MUTED).append("\">").append(esc(m.symbol()))
                        .append("</span>");
            }
            table.append("</td><td align=\"right\" style=\"padding:4px 0;border-top:1px solid #e7e5e4;color:")
                    .append(colour(m.changePercent())).append("\">").append(esc(signedPercent(m.changePercent(), 2)))
                    .append("</td><td align=\"right\" style=\"padding:4px 0 4px 12px;border-top:1px solid #e7e5e4;")
                    .append("color:").append(MUTED).append("\">")
                    .append(m.impact() == null ? "" : esc(signedPounds(m.impact()))).append("</td></tr>");
        }
        row(out, table.append("</table>").toString());
    }

    private static void row(StringBuilder out, String cell) {
        out.append("<tr><td>").append(cell).append("</td></tr>");
    }

    private static String day(LocalDate d) {
        return d == null ? "" : DAY.format(d);
    }

    static String pounds(BigDecimal amount, int decimals) {
        if (amount == null) {
            return "—";
        }
        DecimalFormat f = new DecimalFormat(decimals == 0 ? "#,##0" : "#,##0.00", DecimalFormatSymbols.getInstance(Locale.UK));
        String formatted = f.format(amount.abs().setScale(decimals, RoundingMode.HALF_UP));
        return (amount.signum() < 0 ? "−£" : "£") + formatted;
    }

    static String signedPounds(BigDecimal amount) {
        return amount.signum() > 0 ? "+" + pounds(amount, 2) : pounds(amount, 2);
    }

    static String signedPercent(BigDecimal percent, int decimals) {
        BigDecimal rounded = percent.setScale(decimals, RoundingMode.HALF_UP);
        String digits = rounded.abs().toPlainString() + "%";
        return rounded.signum() > 0 ? "+" + digits : rounded.signum() < 0 ? "−" + digits : digits;
    }

    private static String colour(BigDecimal amount) {
        return amount.signum() > 0 ? GREEN : amount.signum() < 0 ? RED : MUTED;
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s, "UTF-8");
    }
}
