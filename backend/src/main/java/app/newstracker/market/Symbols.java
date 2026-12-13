package app.newstracker.market;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Symbols are stored in Yahoo-style notation: {@code VOD.L} and {@code BT-A.L} in London,
 * {@code AAPL} and {@code BRK-B} in the US. Share classes always use a dash.
 */
public final class Symbols {

    private static final Pattern CANONICAL = Pattern.compile("([A-Z0-9]{1,10}(?:-[A-Z0-9]{1,3})?)(\\.L)?");
    /** US share class written with a dot, as Finnhub and many users do: BRK.B */
    private static final Pattern US_DOT_CLASS = Pattern.compile("([A-Z0-9]{1,10})\\.([A-KM-Z])");
    /** London share class written with a dot: BT.A.L */
    private static final Pattern UK_DOT_CLASS = Pattern.compile("([A-Z0-9]{1,10})\\.([A-Z0-9]{1,3})\\.L");

    private Symbols() {
    }

    public record ParsedSymbol(String symbol, String base, Market market) {
    }

    /** Parses a user- or provider-supplied symbol; empty if it is malformed or on an unsupported market. */
    public static Optional<ParsedSymbol> tryParse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String s = raw.trim().toUpperCase(Locale.ROOT);
        Matcher ukDot = UK_DOT_CLASS.matcher(s);
        if (ukDot.matches()) {
            s = ukDot.group(1) + "-" + ukDot.group(2) + ".L";
        }
        Matcher usDot = US_DOT_CLASS.matcher(s);
        if (usDot.matches()) {
            s = usDot.group(1) + "-" + usDot.group(2);
        }
        Matcher m = CANONICAL.matcher(s);
        if (!m.matches()) {
            return Optional.empty();
        }
        Market market = m.group(2) != null ? Market.UK : Market.US;
        return Optional.of(new ParsedSymbol(s, m.group(1), market));
    }

    /** Like {@link #tryParse} but rejects bad input with a 400 explaining what is supported. */
    public static ParsedSymbol parse(String raw) {
        return tryParse(raw).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Unsupported symbol '" + raw + "'. Use London symbols like VOD.L or US symbols like AAPL."));
    }

    /** Finnhub writes US share classes with a dot (BRK.B); London symbols are the same as Yahoo's. */
    public static String forFinnhub(ParsedSymbol symbol) {
        return symbol.market() == Market.US ? symbol.base().replace('-', '.') : symbol.symbol();
    }
}
