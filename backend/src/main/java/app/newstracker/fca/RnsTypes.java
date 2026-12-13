package app.newstracker.fca;

import java.util.Locale;
import java.util.Set;

/**
 * Which RNS announcement types are routine. Sampled across FTSE companies, daily buyback notices
 * ("Transaction in Own Shares") alone are 30-55% of all announcements; these stay on the company page
 * but off the ticker.
 */
public final class RnsTypes {

    private static final Set<String> NOISY = Set.of(
            "transaction in own shares",
            "total voting rights",
            "admission to trading",
            "block listing interim review",
            "blocklisting interim review",
            "block listing application",
            "holding(s) in company",
            "director declaration",
            "disclosure table (takeover panel use only)",
            "publication of a supplementary prospectus",
            "publication of a prospectus",
            "publication of final terms",
            "notice of agm",
            "doc re");

    private RnsTypes() {
    }

    public static boolean isNoisy(String type) {
        if (type == null) {
            return false;
        }
        String t = type.trim().toLowerCase(Locale.ROOT);
        // Takeover Code dealing disclosures: Form 8.3, Form 8.5 (EPT/RI), Form 8 (OPD) ...
        return NOISY.contains(t) || t.startsWith("form 8") || t.startsWith("transaction in own shares");
    }
}
