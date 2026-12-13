package app.newstracker.companieshouse;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import app.newstracker.companieshouse.CompaniesHouseClient.FilingItem;

/** Human-readable titles for Companies House filings, and which ones are routine. */
public final class ChFilingTitles {

    /** Routine for large listed companies: annual confirmations and frequent share allotments/cancellations. */
    private static final Set<String> NOISY_CATEGORIES = Set.of("confirmation-statement", "capital", "address");

    private ChFilingTitles() {
    }

    public static boolean isNoisy(FilingItem item) {
        return item.category() != null && NOISY_CATEGORIES.contains(item.category());
    }

    public static String title(FilingItem item) {
        Map<String, Object> v = item.descriptionValues() == null ? Map.of() : item.descriptionValues();
        String officer = str(v.get("officer_name"));
        String type = item.type() == null ? "" : item.type();
        String specific = switch (type) {
            case "AP01", "AP02" -> officer == null ? null : "Director appointed: " + officer;
            case "TM01", "TM02" -> officer == null ? null : "Director resigned: " + officer;
            case "AP03" -> officer == null ? null : "Secretary appointed: " + officer;
            case "AA" -> str(v.get("made_up_date")) == null ? "Accounts filed"
                    : "Accounts filed (made up to " + v.get("made_up_date") + ")";
            case "CS01" -> "Confirmation statement";
            case "MR01" -> "Charge registered";
            case "MR04" -> "Charge satisfied";
            default -> null;
        };
        if (specific != null) {
            return specific;
        }
        return humanize(item.description() == null ? type : item.description());
    }

    /** "change-registered-office-address-company-with-date" -> "Change registered office address company". */
    static String humanize(String key) {
        String words = key.replaceAll("-with-.*$", "").replace('-', ' ').trim();
        if (words.isEmpty()) {
            return "Filing";
        }
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    private static String str(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString();
    }
}
