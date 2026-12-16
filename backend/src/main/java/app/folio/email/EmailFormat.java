package app.folio.email;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

/** Number, date and colour formatting shared by every email, so they all read and look the same. */
final class EmailFormat {

    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK);
    static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.UK);
    static final DateTimeFormatter LONG_DAY = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK);
    static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.UK);
    static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK);
    static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("MMM", Locale.UK);
    /** Colours, from the light palette of the app's design tokens (frontend/src/styles/tokens.css). */
    static final String TEXT = "#0f1216";
    static final String TEXT_SOFT = "#2b323b";
    static final String MUTED = "#525c69";
    static final String UP = "#08713b";
    static final String DOWN = "#be1f28";
    static final String LINK = "#0b55a8";
    static final String BORDER = "#d3d8de";
    static final String RULE = "#e6e9ed";
    static final String AXIS = "#aab2bc";
    static final String WHITE = "#ffffff";
    static final String ZEBRA = "#f8f9fa";
    static final String BAR = "#f3f4f6";
    static final String PAGE = "#eef0f2";
    static final String HEADER_BG = "#11151a";
    static final String HEADER_TEXT = "#e8ecf0";
    static final String HEADER_MUTED = "#a3adb9";
    static final String AMBER = "#f5a524";
    static final String FILING = "#8a4b00";
    static final String FILING_BG = "#fff0d6";
    static final String WARNING_TEXT = "#6e4600";
    static final String WARNING_BG = "#fff4dc";
    static final String WARNING_BORDER = "#e8c77a";
    static final String HIGHLIGHT = "#fffaf0";

    private EmailFormat() {
    }

    /** "Hi Steve", or plain "Hi" when there's no name. */
    static String hi(String name) {
        return name == null || name.isBlank() ? "Hi"
                : "Hi " + Character.toUpperCase(name.strip().charAt(0)) + name.strip().substring(1);
    }

    static String day(LocalDate d) {
        return d == null ? "" : DAY.format(d);
    }

    static String pounds(BigDecimal amount, int decimals) {
        if (amount == null) {
            return "—";
        }
        DecimalFormat f = new DecimalFormat(decimals == 0 ? "#,##0" : "#,##0.00",
                DecimalFormatSymbols.getInstance(Locale.UK));
        String formatted = f.format(amount.abs().setScale(decimals, RoundingMode.HALF_UP));
        return (amount.signum() < 0 ? "−£" : "£") + formatted;
    }

    static String signedPounds(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        return amount.signum() > 0 ? "+" + pounds(amount, 2) : pounds(amount, 2);
    }

    static String signedPercent(BigDecimal percent, int decimals) {
        if (percent == null) {
            return "—";
        }
        BigDecimal rounded = percent.setScale(decimals, RoundingMode.HALF_UP);
        String digits = rounded.abs().toPlainString() + "%";
        return rounded.signum() > 0 ? "+" + digits : rounded.signum() < 0 ? "−" + digits : digits;
    }

    /** "+£20.00 (+2.00%)", or just the pounds when the percentage is unknown. */
    static String signedPoundsAndPercent(BigDecimal amount, BigDecimal percent) {
        return signedPounds(amount) + (percent == null ? "" : " (" + signedPercent(percent, 2) + ")");
    }

    static String colour(BigDecimal amount) {
        return amount == null || amount.signum() == 0 ? MUTED : amount.signum() > 0 ? UP : DOWN;
    }

    static String esc(String s) {
        return HtmlUtils.htmlEscape(s, "UTF-8");
    }

    /** A company's line in the AI section: its name, then what happened. */
    private static final Pattern COMPANY_LINE = Pattern.compile("([^:]{1,60}): (.+)");

    /** Stands in for the AI section when there's no news. A fixed line, so it isn't labelled as AI-written. */
    static final String NOTHING_HAPPENED = "Claude found nothing interesting to tell you. "
            + "Your companies are keeping suspiciously quiet.";

    /** Stands in for the AI section when Claude was asked and couldn't write it. A fixed line, so no label. */
    static final String SUMMARY_FAILED = "Claude couldn't put this one together. "
            + "The news is waiting for you in Folio.";

    /** Whether the section is one of our own lines rather than Claude's. */
    private static boolean fixedLine(String section) {
        return NOTHING_HAPPENED.equals(section) || SUMMARY_FAILED.equals(section);
    }

    /** The AI section in the text part, under its heading and label, with a blank line between its lines. */
    static String whatHappenedText(String section) {
        if (fixedLine(section)) {
            return "What happened\n" + section + "\n";
        }
        return "What happened (AI generated)\n" + String.join("\n\n", section.split("\n")) + "\n";
    }

    /**
     * The AI section as a panel: a block for each line, with company names in bold. The "AI generated" badge in
     * the panel's title bar is required for AI-written text.
     */
    static String whatHappenedHtml(String section) {
        String badge = fixedLine(section) ? "" : "<span style=\"font-family:" + EmailWriter.MONO
                + ";font-size:10.5px;letter-spacing:0.06em;text-transform:uppercase;white-space:nowrap;color:" + FILING
                + ";background:" + FILING_BG + ";padding:2px 6px;border-radius:2px\">AI generated</span>";
        StringBuilder lead = new StringBuilder();
        List<String> companies = new ArrayList<>();
        for (String line : section.split("\n")) {
            Matcher company = COMPANY_LINE.matcher(line);
            if (company.matches()) {
                companies.add("<strong style=\"font-weight:600\">" + esc(company.group(1)) + "</strong>"
                        + "<div style=\"color:" + TEXT_SOFT + ";padding-top:2px\">" + esc(company.group(2)) + "</div>");
            } else {
                lead.append("<div style=\"font-weight:500;padding-bottom:8px\">").append(esc(line)).append("</div>");
            }
        }
        StringBuilder body = new StringBuilder("<div class=\"f-cell\" style=\"font-size:14px;line-height:1.5;")
                .append("padding:12px 16px 6px\">").append(lead);
        for (int i = 0; i < companies.size(); i++) {
            body.append("<div style=\"padding:").append(i == 0 ? "0" : "8px").append(" 0 8px")
                    .append(i == companies.size() - 1 ? "" : ";border-bottom:1px solid " + RULE).append("\">")
                    .append(companies.get(i)).append("</div>");
        }
        return EmailWriter.panelHtml("What happened", badge, body.append("</div>").toString());
    }
}
