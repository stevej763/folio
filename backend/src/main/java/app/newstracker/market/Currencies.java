package app.newstracker.market;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;

/**
 * Currency codes, including pence. London prices are quoted in pence: Yahoo says "GBp", others "GBX".
 * Both are stored as GBX and converted to pounds (GBP) for any arithmetic across holdings.
 */
public final class Currencies {

    public static final String GBP = "GBP";
    public static final String GBX = "GBX";

    private Currencies() {
    }

    /** "GBp"/"gbx" -> "GBX"; ISO codes upper-cased. Null for null or unknown codes. */
    public static String normalize(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String trimmed = code.trim();
        if (trimmed.equals("GBp") || trimmed.equalsIgnoreCase(GBX)) {
            return GBX;
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        try {
            return Currency.getInstance(upper).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static boolean isValid(String code) {
        return normalize(code) != null;
    }

    /** The currency amounts are added up in: GBX -> GBP, others unchanged. */
    public static String major(String code) {
        String normalized = normalize(code);
        return GBX.equals(normalized) ? GBP : normalized;
    }

    /** Converts an amount to its major currency: 115.5 GBX -> 1.155 GBP. */
    public static BigDecimal toMajor(BigDecimal amount, String code) {
        if (amount == null) {
            return null;
        }
        return GBX.equals(normalize(code)) ? amount.divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP) : amount;
    }
}
