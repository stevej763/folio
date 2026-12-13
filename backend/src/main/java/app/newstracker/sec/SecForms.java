package app.newstracker.sec;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Which SEC forms are worth showing, how to group them, and human-readable titles. */
public final class SecForms {

    private static final Map<String, String> FORMS = Map.ofEntries(
            Map.entry("8-K", "Material event"),
            Map.entry("10-K", "Annual report"),
            Map.entry("10-Q", "Quarterly report"),
            Map.entry("6-K", "Foreign issuer report"),
            Map.entry("20-F", "Annual report (foreign issuer)"),
            Map.entry("40-F", "Annual report (Canadian issuer)"),
            Map.entry("4", "Insider transaction"),
            Map.entry("144", "Proposed insider sale"),
            Map.entry("DEF 14A", "Proxy statement"),
            Map.entry("S-1", "Registration statement"),
            Map.entry("S-4", "Merger/acquisition registration"),
            Map.entry("SC 13D", "Activist stake (5%+)"),
            Map.entry("SCHEDULE 13D", "Activist stake (5%+)"),
            Map.entry("SC 13G", "Passive stake (5%+)"),
            Map.entry("SCHEDULE 13G", "Passive stake (5%+)"));

    /** 8-K item numbers that say what the event was. */
    private static final Map<String, String> EIGHT_K_ITEMS = Map.ofEntries(
            Map.entry("1.01", "Material agreement"),
            Map.entry("1.02", "Agreement terminated"),
            Map.entry("1.05", "Cybersecurity incident"),
            Map.entry("2.01", "Acquisition or disposition"),
            Map.entry("2.02", "Results of operations"),
            Map.entry("2.03", "New financial obligation"),
            Map.entry("2.05", "Restructuring costs"),
            Map.entry("2.06", "Impairment"),
            Map.entry("3.01", "Delisting notice"),
            Map.entry("4.02", "Prior financials unreliable"),
            Map.entry("5.01", "Change in control"),
            Map.entry("5.02", "Executive or director change"),
            Map.entry("5.07", "Shareholder vote results"),
            Map.entry("7.01", "Regulation FD disclosure"),
            Map.entry("8.01", "Other event"));

    private static final Set<String> BOILERPLATE_ITEMS = Set.of("9.01");

    private SecForms() {
    }

    /** Routine forms: insider sale notices and passive-stake filings stay off the ticker. */
    private static final java.util.Set<String> NOISY = java.util.Set.of("144", "SC 13G", "SCHEDULE 13G");

    public static boolean isTracked(String form) {
        return FORMS.containsKey(baseForm(form));
    }

    public static boolean isNoisy(String form) {
        return NOISY.contains(baseForm(form));
    }

    /** Coarse grouping, aligned with the FCA's RNS category groups where possible. */
    public static String category(String form) {
        return switch (baseForm(form)) {
            case "10-K", "10-Q", "20-F", "40-F", "6-K" -> "Financial Results";
            case "4", "144", "SC 13D", "SCHEDULE 13D", "SC 13G", "SCHEDULE 13G" -> "Holdings";
            case "DEF 14A" -> "General Meetings";
            case "S-1", "S-4" -> "Prospectuses";
            default -> "Material Events";
        };
    }

    public static String title(String form, String items) {
        String label = FORMS.getOrDefault(baseForm(form), form);
        String amended = form.endsWith("/A") ? " (amended)" : "";
        if (baseForm(form).equals("8-K") && items != null && !items.isBlank()) {
            String events = Arrays.stream(items.split(","))
                    .map(String::trim)
                    .filter(i -> !BOILERPLATE_ITEMS.contains(i))
                    .map(EIGHT_K_ITEMS::get)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.joining("; "));
            if (!events.isEmpty()) {
                label = events;
            }
        }
        return form + ": " + label + amended;
    }

    private static String baseForm(String form) {
        return form.endsWith("/A") ? form.substring(0, form.length() - 2) : form;
    }
}
