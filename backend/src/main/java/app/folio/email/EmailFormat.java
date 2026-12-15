package app.folio.email;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.web.util.HtmlUtils;

/** Number, date and colour formatting shared by every email, so they all read and look the same. */
final class EmailFormat {

    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK);
    static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.UK);
    static final DateTimeFormatter LONG_DAY = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK);
    static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.UK);
    static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK);
    static final DateTimeFormatter SHORT_MONTH = DateTimeFormatter.ofPattern("MMM", Locale.UK);
    static final String GREEN = "#1a7f37";
    static final String RED = "#c62828";
    static final String MUTED = "#6b7280";
    static final String TEXT = "#1c1917";
    static final String RULE = "#e7e5e4";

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
        return amount == null || amount.signum() == 0 ? MUTED : amount.signum() > 0 ? GREEN : RED;
    }

    static String esc(String s) {
        return HtmlUtils.htmlEscape(s, "UTF-8");
    }

    /** The AI paragraph in the text part, under its heading and label. */
    static String whatHappenedText(String paragraph) {
        return "What happened (AI generated)\n" + paragraph + "\n";
    }

    /** The AI paragraph as HTML. The "AI generated" label beside the heading is required for AI-written text. */
    static String whatHappenedHtml(String paragraph) {
        return "<div style=\"font-size:13px;font-weight:600;padding-top:24px;padding-bottom:4px\">What happened "
                + "<span style=\"font-weight:400;color:" + MUTED + "\">AI generated</span></div>"
                + "<div style=\"font-size:14px;line-height:1.5\">" + esc(paragraph) + "</div>";
    }
}
