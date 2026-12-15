package app.folio.email;

import static app.folio.email.EmailFormat.MUTED;
import static app.folio.email.EmailFormat.RULE;
import static app.folio.email.EmailFormat.TEXT;
import static app.folio.email.EmailFormat.esc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Writes an email's plain-text and HTML parts side by side, so the two always carry the same content. The
 * HTML is one centred table with inline styles, which is what email clients render reliably.
 */
final class EmailWriter {

    /** A run of text, optionally coloured or bold. */
    record Span(String text, String colour, boolean bold) {
    }

    /** A table cell; the first in a row is left-aligned, the rest right-aligned. */
    record Cell(String text, String colour) {
    }

    private final StringBuilder text = new StringBuilder();
    private final StringBuilder html = new StringBuilder();

    EmailWriter() {
        html.append("<!DOCTYPE html><html><body style=\"margin:0;padding:24px;background:#f5f5f4;")
                .append("font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;")
                .append("color:").append(TEXT).append("\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"max-width:560px;margin:0 auto;background:#ffffff;border-radius:8px;padding:24px\">")
                .append(EmailLogo.ROW);
    }

    static Span plain(String text) {
        return new Span(text, null, false);
    }

    static Span coloured(String text, String colour) {
        return new Span(text, colour, false);
    }

    static Span muted(String text) {
        return new Span(text, MUTED, false);
    }

    static Cell cell(String text) {
        return new Cell(text, null);
    }

    static Cell cell(String text, String colour) {
        return new Cell(text, colour);
    }

    /** An ordinary paragraph. */
    EmailWriter paragraph(String style, Span... spans) {
        return line(style, "\n", spans);
    }

    /** A line with no blank line after it in the text part. */
    EmailWriter line(String style, Span... spans) {
        return line(style, "", spans);
    }

    private EmailWriter line(String style, String after, Span... spans) {
        StringBuilder cell = new StringBuilder("<div style=\"").append(style).append("\">");
        for (Span s : spans) {
            text.append(s.text());
            if (s.colour() == null && !s.bold()) {
                cell.append(esc(s.text()));
            } else {
                cell.append("<span style=\"").append(s.colour() == null ? "" : "color:" + s.colour() + ";")
                        .append(s.bold() ? "font-weight:600;" : "").append("\">").append(esc(s.text()))
                        .append("</span>");
            }
        }
        text.append('\n').append(after);
        row(cell.append("</div>").toString());
        return this;
    }

    /** A blank line in the text part, between the headline and the sections. */
    EmailWriter gap() {
        text.append('\n');
        return this;
    }

    /** The AI "What happened" paragraph; nothing when null. */
    EmailWriter whatHappened(String paragraph) {
        if (paragraph != null) {
            text.append(EmailFormat.whatHappenedText(paragraph)).append('\n');
            row(EmailFormat.whatHappenedHtml(paragraph));
        }
        return this;
    }

    /** A titled table; {@code note} (may be null) follows the title in grey. Nothing when there are no rows. */
    EmailWriter table(String title, String note, List<List<Cell>> rows) {
        if (rows.isEmpty()) {
            return this;
        }
        text.append(title).append(note == null ? "" : " — " + note).append('\n');
        StringBuilder t = new StringBuilder("<div style=\"font-size:13px;font-weight:600;padding-top:24px;")
                .append("padding-bottom:4px\">").append(esc(title));
        if (note != null) {
            t.append(" <span style=\"font-weight:400;color:").append(MUTED).append("\">").append(esc(note))
                    .append("</span>");
        }
        t.append("</div><table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"font-size:14px\">");
        for (List<Cell> r : rows) {
            List<String> parts = new ArrayList<>();
            t.append("<tr>");
            for (int i = 0; i < r.size(); i++) {
                Cell c = r.get(i);
                if (!c.text().isEmpty()) {
                    parts.add(c.text());
                }
                t.append("<td").append(i == 0 ? "" : " align=\"right\"").append(" style=\"padding:4px 0")
                        .append(i == 0 ? "" : " 4px 12px").append(";border-top:1px solid ").append(RULE)
                        .append(c.colour() == null ? "" : ";color:" + c.colour()).append("\">")
                        .append(esc(c.text())).append("</td>");
            }
            t.append("</tr>");
            text.append("  ").append(String.join("  ", parts)).append('\n');
        }
        text.append('\n');
        row(t.append("</table>").toString());
        return this;
    }

    static List<Cell> cells(Cell... cells) {
        return Arrays.asList(cells);
    }

    /** The "Open Folio" link at the foot, when the app's address is known. */
    EmailWriter link(String appUrl) {
        if (appUrl != null) {
            text.append("Open Folio: ").append(appUrl).append('\n');
            row("<div style=\"padding-top:24px\"><a href=\"" + esc(appUrl) + "\" style=\"color:#2563eb\">"
                    + "Open Folio</a></div>");
        }
        return this;
    }

    String text() {
        return text.toString().stripTrailing() + "\n";
    }

    String html() {
        return html + "</table></body></html>";
    }

    private void row(String cell) {
        html.append("<tr><td>").append(cell).append("</td></tr>");
    }
}
