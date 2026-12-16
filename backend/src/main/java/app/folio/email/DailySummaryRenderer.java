package app.folio.email;

import static app.folio.email.EmailFormat.day;
import static app.folio.email.EmailFormat.hi;
import static app.folio.email.EmailFormat.pounds;
import static app.folio.email.EmailFormat.signedPercent;
import static app.folio.email.EmailFormat.signedPounds;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import app.folio.email.DailySummary.IndexMove;
import app.folio.email.DailySummary.Mover;

/**
 * Turns a {@link DailySummary} into an email: a subject, a plain-text part and an HTML part. The HTML is
 * built from {@link EmailWriter}'s blocks. No template engine: it is short and fixed.
 */
public final class DailySummaryRenderer {

    public record Email(String subject, String text, String html) {
    }

    private static final DateTimeFormatter SUBJECT_DAY = EmailFormat.LONG_DAY;

    private static final String STALE = "No newer snapshot was taken, so these are the latest figures.";

    private DailySummaryRenderer() {
    }

    /** {@code name} is who the greeting is for (the login name); null or blank leaves it as plain "Hi". */
    public static Email render(DailySummary s, String name, String appUrl) {
        return render(s, name, appUrl, null);
    }

    /** {@code whatHappened} is the AI paragraph; null leaves it out. */
    public static Email render(DailySummary s, String name, String appUrl, String whatHappened) {
        return new Email(subject(s), text(s, name, appUrl, whatHappened), html(s, name, appUrl, whatHappened));
    }

    /** "Hi Steve, here's your daily portfolio update for Friday 11 Dec." */
    static String greeting(DailySummary s, String name) {
        return hi(name) + ", here's your daily portfolio update for " + SUBJECT_DAY.format(s.asOf()) + ".";
    }

    /** Named for the day of the close the figures are from, e.g. Friday's on a Monday morning. */
    static String subject(DailySummary s) {
        return "Daily Portfolio Update for " + SUBJECT_DAY.format(s.asOf());
    }

    private static String text(DailySummary s, String name, String appUrl, String whatHappened) {
        StringBuilder out = new StringBuilder();
        out.append(greeting(s, name)).append("\n\n");
        String quip = DailyQuips.pick(s.asOf(), s.dayChangePercent());
        if (quip != null) {
            out.append(quip).append("\n\n");
        }
        if (s.stale()) {
            out.append(STALE).append("\n\n");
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
        if (whatHappened != null) {
            out.append('\n').append(EmailFormat.whatHappenedText(whatHappened));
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
        long beaten = s.indices().stream().filter(i -> EmailWriter.lead(s.dayChangePercent(), i).signum() > 0).count();
        int n = s.indices().size();
        if (beaten == n) {
            return n == 1 ? "You beat it." : "You beat all " + n + ".";
        }
        if (beaten == 0) {
            return n == 1 ? "It beat you." : "You didn't beat any of them.";
        }
        return "You beat " + beaten + " of " + n + ".";
    }

    /** "Beat it by 0.69 pts", "Behind by 0.41 pts" or "Level". */
    static String verdict(DailySummary s, IndexMove i) {
        BigDecimal lead = EmailWriter.lead(s.dayChangePercent(), i);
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

    private static String html(DailySummary s, String name, String appUrl, String whatHappened) {
        EmailWriter w = new EmailWriter("Daily · " + day(s.asOf()));
        w.greeting(greeting(s, name), DailyQuips.pick(s.asOf(), s.dayChangePercent()));
        if (s.stale()) {
            w.warning(STALE);
        }
        String change = s.dayChange() == null ? ""
                : EmailWriter.changeLine(s.dayChange(), s.dayChangePercent(), null, "since " + day(s.baseline()));
        w.hero("Portfolio value", s.value(), change, s.totalGain(), s.totalGainPercent(), s.netContributed(),
                s.cash());
        w.whatHappened(whatHappened);
        String headline = marketsHeadline(s);
        if (headline != null) {
            w.markets("Today", headline, s.dayChangePercent(), s.indices());
        }
        w.movers("Today", s.gainers(), s.losers());
        return w.footer("daily update", appUrl).html();
    }
}
