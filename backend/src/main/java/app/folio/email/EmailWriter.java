package app.folio.email;

import static app.folio.email.EmailFormat.AMBER;
import static app.folio.email.EmailFormat.BAR;
import static app.folio.email.EmailFormat.BORDER;
import static app.folio.email.EmailFormat.DOWN;
import static app.folio.email.EmailFormat.HEADER_BG;
import static app.folio.email.EmailFormat.HEADER_MUTED;
import static app.folio.email.EmailFormat.HEADER_TEXT;
import static app.folio.email.EmailFormat.LINK;
import static app.folio.email.EmailFormat.MUTED;
import static app.folio.email.EmailFormat.PAGE;
import static app.folio.email.EmailFormat.RULE;
import static app.folio.email.EmailFormat.TEXT;
import static app.folio.email.EmailFormat.UP;
import static app.folio.email.EmailFormat.WARNING_BG;
import static app.folio.email.EmailFormat.WARNING_BORDER;
import static app.folio.email.EmailFormat.WARNING_TEXT;
import static app.folio.email.EmailFormat.WHITE;
import static app.folio.email.EmailFormat.ZEBRA;
import static app.folio.email.EmailFormat.colour;
import static app.folio.email.EmailFormat.esc;
import static app.folio.email.EmailFormat.pounds;
import static app.folio.email.EmailFormat.signedPercent;
import static app.folio.email.EmailFormat.signedPounds;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;

/**
 * Writes an email's plain-text and HTML parts side by side, from the building blocks every email shares: the
 * header, hero, panels and their tables, button and footer. The HTML is nested tables with inline styles,
 * which is what email clients render reliably. The one {@code <style>} block only tightens things up on a
 * phone, in the clients that read it.
 */
final class EmailWriter {

    static final String SANS = "'IBM Plex Sans',-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,"
            + "Arial,sans-serif";
    static final String MONO = "'IBM Plex Mono',ui-monospace,SFMono-Regular,Menlo,Consolas,monospace";

    private static final String TABLE = "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" "
            + "cellspacing=\"0\"";
    private static final String LABEL = "font-family:" + MONO + ";font-size:11px;letter-spacing:0.06em;"
            + "text-transform:uppercase;font-weight:500;color:" + MUTED;
    private static final String PHONE = "<style>@media (max-width:480px){.f-body{padding:8px!important}"
            + ".f-gutter{padding-left:12px!important;padding-right:12px!important}"
            + ".f-cell{padding-left:8px!important;padding-right:8px!important}"
            + ".f-lead{padding-left:8px!important}.f-num{width:auto!important}.f-bar{display:none!important}}</style>";

    private final StringBuilder text = new StringBuilder();
    private final StringBuilder html = new StringBuilder();

    /** {@code period} is what the header says the email covers, such as "Daily · Mon 14 Dec". */
    EmailWriter(String period) {
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"color-scheme\" content=\"light\">")
                .append("<meta name=\"supported-color-schemes\" content=\"light\">").append(PHONE)
                .append("</head><body class=\"f-body\" bgcolor=\"").append(PAGE).append("\" style=\"margin:0;")
                .append("padding:24px;background:").append(PAGE).append(";font-family:").append(SANS)
                .append(";font-size:14px;line-height:1.45;color:").append(TEXT).append("\">")
                .append(TABLE).append(" align=\"center\" bgcolor=\"").append(WHITE)
                .append("\" style=\"max-width:640px;margin:0 auto;background:").append(WHITE)
                .append(";border:1px solid ").append(BORDER).append("\">");
        header(period);
    }

    private void header(String period) {
        row("class=\"f-gutter\" bgcolor=\"" + HEADER_BG + "\" style=\"background:" + HEADER_BG
                        + ";border-bottom:2px solid " + AMBER + ";padding:14px 24px\"",
                TABLE + "><tr><td width=\"22\">" + EmailLogo.IMG + "</td><td style=\"padding-left:10px;font-family:"
                        + MONO + ";font-size:14px;font-weight:600;letter-spacing:0.14em;color:" + HEADER_TEXT
                        + "\">FOLIO</td><td align=\"right\" style=\"padding-left:12px;font-family:" + MONO
                        + ";font-size:11px;letter-spacing:0.06em;text-transform:uppercase;color:" + HEADER_MUTED
                        + "\">" + esc(period) + "</td></tr></table>");
    }

    /** Adds to the plain-text part. */
    EmailWriter text(String more) {
        text.append(more);
        return this;
    }

    /** The greeting, with the quip (may be null) under it. */
    EmailWriter greeting(String greeting, String quip) {
        row(gutter("24px", "0"), "<div style=\"font-size:14px\">" + esc(greeting) + "</div>" + (quip == null ? ""
                : "<div style=\"font-size:13px;font-style:italic;color:" + MUTED + ";padding-top:4px\">" + esc(quip)
                        + "</div>"));
        return this;
    }

    /** A boxed notice, under the greeting. */
    EmailWriter warning(String notice) {
        row(gutter("12px", "0"), TABLE + "><tr><td bgcolor=\"" + WARNING_BG + "\" style=\"background:" + WARNING_BG
                + ";border:1px solid " + WARNING_BORDER + ";color:" + WARNING_TEXT + ";font-size:13px;"
                + "padding:8px 12px\">" + esc(notice) + "</td></tr></table>");
        return this;
    }

    /**
     * The portfolio's value, the lines under it (from {@link #changeLine}, {@link #comparisonLine} and
     * {@link #mutedLine}) and the strip of total gain, money paid in and cash. A figure that's null has no cell.
     */
    EmailWriter hero(String label, BigDecimal value, String lines, BigDecimal totalGain, BigDecimal totalGainPercent,
                     BigDecimal paidIn, BigDecimal cash) {
        StringBuilder hero = new StringBuilder("<div style=\"").append(LABEL).append("\">").append(esc(label))
                .append("</div><div style=\"font-family:").append(MONO).append(";font-size:34px;font-weight:600;")
                .append("letter-spacing:-0.01em;line-height:1.15;padding-top:4px\">").append(esc(pounds(value, 2)))
                .append("</div>").append(lines);
        List<String[]> facts = new ArrayList<>();
        if (totalGain != null) {
            String figure = "<span style=\"color:" + colour(totalGain) + "\">" + esc(signedPounds(totalGain))
                    + "</span>";
            String percent = totalGainPercent == null ? "" : "<div style=\"font-size:12px;font-weight:400;color:"
                    + colour(totalGain) + "\">" + esc(signedPercent(totalGainPercent, 2)) + "</div>";
            facts.add(new String[] {"Total gain", figure + percent});
        }
        if (paidIn != null) {
            facts.add(new String[] {"Paid in", esc(pounds(paidIn, 2))});
        }
        if (cash != null) {
            facts.add(new String[] {"Cash", esc(pounds(cash, 2))});
        }
        if (!facts.isEmpty()) {
            hero.append(TABLE).append(" style=\"margin-top:20px;border-top:1px solid ").append(BORDER)
                    .append(";border-bottom:1px solid ").append(BORDER).append("\"><tr>");
            for (int i = 0; i < facts.size(); i++) {
                hero.append("<td width=\"").append(100 / facts.size()).append("%\" valign=\"top\" style=\"padding:10px ")
                        .append(i == facts.size() - 1 ? "0" : "10px").append(" 10px ").append(i == 0 ? "0" : "10px")
                        .append(i == 0 ? "" : ";border-left:1px solid " + RULE).append("\"><div style=\"")
                        .append(LABEL).append("\">").append(facts.get(i)[0]).append("</div><div style=\"font-family:")
                        .append(MONO).append(";font-size:14px;font-weight:600;padding-top:2px\">")
                        .append(facts.get(i)[1]).append("</div></td>");
            }
            hero.append("</tr></table>");
        }
        row(gutter("20px", "24px"), hero.toString());
        return this;
    }

    /**
     * "+£386.12  +0.81% since Fri 11 Dec", the figures in the change's colour. {@code over} (may be null) names the
     * period, before {@code since}, which stays on one line.
     */
    static String changeLine(BigDecimal amount, BigDecimal percent, String over, String since) {
        return "<div style=\"font-family:" + MONO + ";font-size:15px;padding-top:6px\">"
                + "<span style=\"font-weight:600;color:" + colour(amount) + "\">" + figures(amount, percent)
                + "</span> <span style=\"font-size:13px;color:" + MUTED + "\">" + (over == null ? "" : esc(over) + ", ")
                + "<span style=\"white-space:nowrap\">" + esc(since) + "</span></span></div>";
    }

    /** "Last week −£204.10  −0.43%", to sit beside others in {@link #comparisonLine}. */
    static String comparison(String label, BigDecimal amount, BigDecimal percent) {
        return "<span style=\"white-space:nowrap\"><span style=\"color:" + MUTED + "\">" + esc(label)
                + "</span> <span style=\"color:" + colour(amount) + "\">" + figures(amount, percent) + "</span></span>";
    }

    static String comparisonLine(List<String> comparisons) {
        return comparisons.isEmpty() ? "" : "<div style=\"font-family:" + MONO + ";font-size:12px;padding-top:4px\">"
                + String.join(" <span style=\"color:" + MUTED + "\">&middot;</span> ", comparisons) + "</div>";
    }

    /** What goes where the change would, when there's none to show. */
    static String mutedLine(String line) {
        return "<div style=\"font-size:13px;color:" + MUTED + ";padding-top:6px\">" + esc(line) + "</div>";
    }

    private static String figures(BigDecimal amount, BigDecimal percent) {
        return esc(signedPounds(amount)) + (percent == null ? "" : "&nbsp; " + esc(signedPercent(percent, 2)));
    }

    /** A line of small print on its own, outside any panel. */
    EmailWriter note(String note) {
        row(gutter("0", "20px"), "<div style=\"font-size:13px;color:" + MUTED + "\">" + esc(note) + "</div>");
        return this;
    }

    /** The AI "What happened" panel; nothing when null. Its plain text is the caller's to write. */
    EmailWriter whatHappened(String section) {
        if (section != null) {
            row(gutter("0", "20px"), EmailFormat.whatHappenedHtml(section));
        }
        return this;
    }

    /** A boxed section with a title bar; {@code right} is HTML for the right of the bar, or empty. */
    EmailWriter panel(String title, String right, String body) {
        row(gutter("0", "20px"), panelHtml(title, right, body));
        return this;
    }

    static String panelHtml(String title, String right, String body) {
        return TABLE + " style=\"border:1px solid " + BORDER + "\"><tr><td class=\"f-cell\" bgcolor=\"" + BAR
                + "\" style=\"background:" + BAR + ";border-bottom:1px solid " + BORDER + ";padding:8px 16px\">" + TABLE
                + "><tr><td style=\"" + LABEL + ";color:" + TEXT + "\">" + esc(title) + "</td>"
                + (right.isEmpty() ? "" : "<td align=\"right\" style=\"padding-left:8px\">" + right + "</td>")
                + "</tr></table></td></tr><tr><td>" + body + "</td></tr></table>";
    }

    /** A count or verdict for a panel's title bar. */
    static String label(String words) {
        return "<span style=\"" + LABEL + "\">" + esc(words) + "</span>";
    }

    /** A money total for a panel's title bar, with an optional remark after it. */
    static String total(String money, String remark) {
        return "<span style=\"font-family:" + MONO + ";font-size:13px;font-weight:600\">" + esc(money) + "</span>"
                + (remark == null ? "" : " <span style=\"font-family:" + MONO + ";font-size:12px;color:" + MUTED
                        + "\">" + esc(remark) + "</span>");
    }

    /**
     * The portfolio against the indices, the difference in percentage points.
     *
     * @param column   what the % column covers: "Today", "Week", "Month" or "Year"
     * @param headline "You beat 2 of 3."
     */
    EmailWriter markets(String column, String headline, BigDecimal mine, List<IndexMove> indices) {
        Table t = new Table().header(Cell.of("Index"), Cell.number(column), Cell.number("You vs it"));
        t.row(Cell.of("Your portfolio").bold(), Cell.number(signedPercent(mine, 2)).colour(colour(mine)).bold(),
                Cell.number("—").colour(MUTED));
        for (IndexMove i : indices) {
            BigDecimal lead = lead(mine, i);
            String sign = lead.signum() > 0 ? "+" : lead.signum() < 0 ? "−" : "";
            t.row(Cell.of(i.label()), Cell.number(signedPercent(i.changePercent(), 2)).colour(colour(i.changePercent())),
                    Cell.number(sign + lead.abs().toPlainString() + " pts").colour(colour(lead)));
        }
        return panel("Against the market", label(headline.replaceFirst("\\.$", "")), t.html());
    }

    /** How far the portfolio was ahead of the index, in percentage points, as both are shown (2 dp). */
    static BigDecimal lead(BigDecimal mine, IndexMove i) {
        return mine.setScale(2, RoundingMode.HALF_UP).subtract(i.changePercent().setScale(2, RoundingMode.HALF_UP));
    }

    /** The gainers over the fallers, in one panel; nothing when there are neither. */
    EmailWriter movers(String when, List<Mover> gainers, List<Mover> losers) {
        if (gainers.isEmpty() && losers.isEmpty()) {
            return this;
        }
        String body = moverTable("▲ Gainers", UP, gainers)
                + (gainers.isEmpty() || losers.isEmpty() ? ""
                        : "<div style=\"border-top:1px solid " + BORDER + ";font-size:0;line-height:0\"></div>")
                + moverTable("▼ Fallers", DOWN, losers);
        return panel("Top movers", label(when), body);
    }

    private static String moverTable(String heading, String headingColour, List<Mover> movers) {
        if (movers.isEmpty()) {
            return "";
        }
        Table t = new Table().header(Cell.of(heading).colour(headingColour), Cell.number("%"), Cell.number("£"));
        for (Mover m : movers) {
            String ticker = m.symbol() == null ? "" : "<span style=\"font-family:" + MONO + ";font-size:12px;"
                    + "font-weight:600;color:" + LINK + ";padding-right:2px\">" + esc(m.symbol()) + "</span> ";
            t.row(Cell.html(ticker + esc(m.name())),
                    Cell.number(signedPercent(m.changePercent(), 2)).colour(colour(m.changePercent())),
                    m.impact() == null ? Cell.number("—").colour(MUTED) : Cell.number(signedPounds(m.impact())));
        }
        return t.html();
    }

    /** The "Open Folio" button, when the app's address is known, then the footer. */
    EmailWriter footer(String kind, String appUrl) {
        if (appUrl != null) {
            row(gutter("8px", "28px"), "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\"><tr>"
                    + "<td bgcolor=\"" + HEADER_BG + "\" style=\"background:" + HEADER_BG + ";border-radius:2px\">"
                    + "<a href=\"" + esc(appUrl) + "\" style=\"display:inline-block;padding:12px 20px;font-family:"
                    + MONO + ";font-size:12px;font-weight:600;letter-spacing:0.1em;text-decoration:none;color:" + AMBER
                    + "\">OPEN FOLIO →</a></td></tr></table>");
        }
        String settings = appUrl == null ? "" : "<td align=\"right\" style=\"padding-left:12px\"><a href=\""
                + esc(appUrl + "/settings#email") + "\" style=\"color:" + LINK + "\">Email settings</a></td>";
        row("class=\"f-gutter\" bgcolor=\"" + BAR + "\" style=\"background:" + BAR + ";border-top:1px solid " + BORDER
                        + ";padding:14px 24px\"",
                TABLE + " style=\"font-size:12px;color:" + MUTED + "\"><tr><td>Folio · " + esc(kind) + "</td>" + settings
                        + "</tr></table>");
        return this;
    }

    String text() {
        return text.toString().stripTrailing() + "\n";
    }

    String html() {
        return html + "</table></body></html>";
    }

    private static String gutter(String top, String bottom) {
        return "class=\"f-gutter\" style=\"padding:" + top + " 24px " + bottom + "\"";
    }

    private void row(String attributes, String content) {
        html.append("<tr><td ").append(attributes).append('>').append(content).append("</td></tr>");
    }

    /**
     * A cell of a {@link Table}. {@code content} is HTML. A number is right-aligned, unwrapped and in the
     * monospace font.
     *
     * @param width in px, or 0 to take what's left
     */
    record Cell(String content, boolean number, String colour, boolean strong, int width, String style, String css) {

        /** The width of a numeric column, fixed so that tables stacked in a panel line up. */
        private static final int NUMBER = 104;

        static Cell of(String text) {
            return html(esc(text));
        }

        static Cell html(String content) {
            return new Cell(content, false, null, false, 0, "", "f-cell");
        }

        static Cell number(String text) {
            return numberHtml(esc(text));
        }

        static Cell numberHtml(String content) {
            return new Cell(content, true, null, false, NUMBER, "", "f-cell f-num");
        }

        /** A narrow first column, such as a BUY tag: it runs up to the cell after it. */
        static Cell lead(String content, int width) {
            return new Cell(content, false, null, false, width, "padding-right:0;", "f-lead");
        }

        Cell colour(String c) {
            return new Cell(content, number, c, strong, width, style, css);
        }

        Cell bold() {
            return new Cell(content, number, colour, true, width, style, css);
        }

        Cell width(int w) {
            return new Cell(content, number, colour, strong, w, style, css);
        }

        /** More inline style, ending in a semicolon. */
        Cell style(String more) {
            return new Cell(content, number, colour, strong, width, style + more, css);
        }

        /** Another class for the phone's rules. */
        Cell css(String more) {
            return new Cell(content, number, colour, strong, width, style, css + " " + more);
        }
    }

    /** A panel's table: ruled and striped rows, with an optional column-header row. */
    static final class Table {

        private final List<Cell[]> rows = new ArrayList<>();
        private final List<String> footers = new ArrayList<>();
        private Cell[] header;

        Table header(Cell... cells) {
            header = cells;
            return this;
        }

        Table row(Cell... cells) {
            rows.add(cells);
            return this;
        }

        /**
         * A last row across the whole table. {@code style} sets its colours and size; a {@code background} of null
         * carries on the stripes.
         */
        Table footer(String content, String background, String style) {
            String bg = background != null ? background : rows.size() % 2 == 1 ? ZEBRA : WHITE;
            footers.add("<td class=\"f-cell\" colspan=\"" + columns() + "\" bgcolor=\"" + bg + "\" style=\"background:"
                    + bg + ";padding:8px 16px;" + style + "\">" + content + "</td>");
            return this;
        }

        private int columns() {
            return header != null ? header.length : rows.getFirst().length;
        }

        String html() {
            StringBuilder t = new StringBuilder(TABLE).append(" style=\"font-size:13px\">");
            if (header != null) {
                t.append("<tr>");
                for (Cell c : header) {
                    open(t, c, WHITE);
                    t.append("padding:7px 16px;border-bottom:1px solid ").append(RULE).append(";font-family:")
                            .append(MONO).append(";font-size:10.5px;letter-spacing:0.06em;text-transform:uppercase;")
                            .append("font-weight:500;color:").append(c.colour() == null ? MUTED : c.colour())
                            .append(';').append(c.style()).append("\">").append(c.content()).append("</td>");
                }
                t.append("</tr>");
            }
            for (int r = 0; r < rows.size(); r++) {
                t.append("<tr>");
                for (Cell c : rows.get(r)) {
                    open(t, c, r % 2 == 1 ? ZEBRA : WHITE);
                    t.append("padding:7px 16px;")
                            .append(r < rows.size() - 1 ? "border-bottom:1px solid " + RULE + ";" : "")
                            .append(c.number() ? "white-space:nowrap;font-family:" + MONO + ";" : "")
                            .append(c.colour() == null ? "" : "color:" + c.colour() + ";")
                            .append(c.strong() ? "font-weight:600;" : "").append(c.style()).append("\">")
                            .append(c.content()).append("</td>");
                }
                t.append("</tr>");
            }
            for (String footer : footers) {
                t.append("<tr>").append(footer).append("</tr>");
            }
            return t.append("</table>").toString();
        }

        /** The cell's opening tag, up to and into its style attribute. */
        private static void open(StringBuilder t, Cell c, String background) {
            t.append("<td class=\"").append(c.css()).append("\" valign=\"baseline\"")
                    .append(c.number() ? " align=\"right\"" : "")
                    .append(c.width() == 0 ? "" : " width=\"" + c.width() + "\"").append(" bgcolor=\"")
                    .append(background).append("\" style=\"background:").append(background).append(';')
                    .append(c.width() == 0 ? "" : "width:" + c.width() + "px;");
        }
    }
}
