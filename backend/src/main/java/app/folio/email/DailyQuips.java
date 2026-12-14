package app.folio.email;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A light-hearted line for the daily email, chosen by how the day went. The pick is fixed per date, so a test
 * send and that day's scheduled email say the same thing. Edit the lists freely.
 */
final class DailyQuips {

    private static final BigDecimal BIG = new BigDecimal("2");
    private static final BigDecimal FLAT = new BigDecimal("0.1");

    static final List<String> BIG_UP = List.of(
            "Steady on. Someone get the good biscuits out.",
            "The portfolio has been at the protein shakes again.",
            "Up this much? Try not to mention it at dinner.",
            "A day like this is why you don't check it on the bad ones.",
            "Rocket emoji. Several rocket emojis.");

    static final List<String> UP = List.of(
            "Up a bit. Modest, tasteful, very British.",
            "Green is a lovely colour on you.",
            "The compounding gnomes have been busy.",
            "Small gains: the financial equivalent of finding a fiver in your coat.",
            "Another day, another slightly larger number.");

    static final List<String> FLAT_DAY = List.of(
            "The market had a cup of tea and a sit down.",
            "Nothing to see here. Which is, honestly, fine.",
            "Flat as a pancake, and about as exciting.",
            "Your money spent the day thinking about its life choices.");

    static final List<String> DOWN = List.of(
            "A little dip. Shares are on sale, if you squint.",
            "Down a touch. Long term, long term, long term.",
            "The market is just stretching before the next run. Probably.",
            "Red is just green that's having a bad day.",
            "Don't worry, the line goes up eventually. That's the whole idea.");

    static final List<String> BIG_DOWN = List.of(
            "Deep breaths. Close the app. Go for a walk.",
            "Well, that's character building.",
            "Look on the bright side: it's not a loss until you sell.",
            "The portfolio fell over. It'll get back up. It always has so far.",
            "Today is a great day to not look at your portfolio. Oops.");

    private DailyQuips() {
    }

    /** The day's line, or null when there's no change to talk about (the first snapshot). */
    static String pick(LocalDate day, BigDecimal changePercent) {
        if (changePercent == null) {
            return null;
        }
        List<String> pool = changePercent.compareTo(BIG) >= 0 ? BIG_UP
                : changePercent.compareTo(BIG.negate()) <= 0 ? BIG_DOWN
                : changePercent.abs().compareTo(FLAT) < 0 ? FLAT_DAY
                : changePercent.signum() > 0 ? UP : DOWN;
        return pool.get(Math.floorMod(day.toEpochDay(), pool.size()));
    }
}
