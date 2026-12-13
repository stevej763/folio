package app.newstracker.common;

import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Tickers {

    private static final Pattern VALID = Pattern.compile("[A-Z0-9][A-Z0-9.\\-]{0,15}");

    private Tickers() {
    }

    /** Upper-cases and validates a user-supplied ticker; rejects anything that is not ticker-shaped. */
    public static String normalize(String raw) {
        String ticker = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!VALID.matcher(ticker).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ticker: " + raw);
        }
        return ticker;
    }
}
