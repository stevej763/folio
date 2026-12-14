package app.folio.email;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A light-hearted opening line for the round-ups, chosen by how the period went; "%s" is the period ("week",
 * "month" or "year"). Longer periods move further, so the thresholds grow with them. The pick is fixed per
 * period, so a test send and the scheduled email agree. Edit the lists freely.
 */
final class RoundupQuips {

    static final List<String> BIG_UP = List.of(
            "What a %s. Frame this one.",
            "A %s like this is why you don't sell in a panic.",
            "The portfolio had a %s to remember. Try to stay humble.",
            "Champagne is optional. Smugness is mandatory.");

    static final List<String> UP = List.of(
            "A good %s. Nothing flashy, just quietly going the right way.",
            "Up on the %s. The compounding gnomes clocked in every day.",
            "Another %s, another slightly bigger number.",
            "Steady progress. Your future self says thanks.");

    static final List<String> FLAT = List.of(
            "A quiet %s. The market mostly drank tea.",
            "Not much happened this %s, and that's fine.",
            "Flat-ish. Patience is the whole strategy.");

    static final List<String> DOWN = List.of(
            "A slightly soggy %s. Zoom out.",
            "Down on the %s. Shares are on sale, if you squint.",
            "Not the %s's finest hour. Long term, long term, long term.",
            "Red this %s. It's not a loss until you sell.");

    static final List<String> BIG_DOWN = List.of(
            "A rough %s. Deep breaths, close the app, go for a walk.",
            "Well, that %s was character building.",
            "The portfolio fell over this %s. It's got back up every time so far.");

    private RoundupQuips() {
    }

    /** The line for the period ending {@code end}, or null when there's no change to talk about. */
    static String pick(EmailKind kind, LocalDate end, BigDecimal changePercent) {
        if (changePercent == null) {
            return null;
        }
        BigDecimal big = switch (kind) {
            case WEEKLY -> new BigDecimal("3");
            case MONTHLY -> new BigDecimal("5");
            default -> new BigDecimal("10");
        };
        BigDecimal flat = switch (kind) {
            case WEEKLY -> new BigDecimal("0.25");
            case MONTHLY -> new BigDecimal("0.5");
            default -> new BigDecimal("1");
        };
        List<String> pool = changePercent.compareTo(big) >= 0 ? BIG_UP
                : changePercent.compareTo(big.negate()) <= 0 ? BIG_DOWN
                : changePercent.abs().compareTo(flat) < 0 ? FLAT
                : changePercent.signum() > 0 ? UP : DOWN;
        String word = switch (kind) {
            case WEEKLY -> "week";
            case MONTHLY -> "month";
            default -> "year";
        };
        return pool.get(Math.floorMod(end.toEpochDay(), pool.size())).formatted(word);
    }
}
