package app.newstracker.trading212;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.newstracker.market.Symbols;
import app.newstracker.market.Symbols.ParsedSymbol;

/**
 * Converts Trading 212 tickers to the app's Yahoo-style symbols. T212 marks the market with a suffix:
 * {@code AAPL_US_EQ} is a US listing, and a lowercase letter before {@code _EQ} marks a European one,
 * {@code l} for London ({@code VODl_EQ}). Share classes are written with an underscore, dot or slash
 * ({@code BRK_B_US_EQ}) and become a dash ({@code BRK-B}). Other markets are not supported, so they give
 * an empty result; callers then fall back to the ISIN.
 */
public final class Trading212Symbols {

    private static final Pattern US = Pattern.compile("([A-Z0-9][A-Z0-9_./]*)_US_EQ");
    private static final Pattern LONDON = Pattern.compile("([A-Z0-9][A-Z0-9_./]*)l_EQ");

    private Trading212Symbols() {
    }

    public static Optional<ParsedSymbol> toSymbol(String ticker) {
        if (ticker == null) {
            return Optional.empty();
        }
        String t = ticker.strip();
        Matcher us = US.matcher(t);
        if (us.matches()) {
            return Symbols.tryParse(shareClass(us.group(1)));
        }
        Matcher london = LONDON.matcher(t);
        if (london.matches()) {
            return Symbols.tryParse(shareClass(london.group(1)) + ".L");
        }
        return Optional.empty();
    }

    private static String shareClass(String base) {
        return base.replaceAll("[_./]+$", "").replaceAll("[_./]", "-");
    }
}
