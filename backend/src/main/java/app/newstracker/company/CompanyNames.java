package app.newstracker.company;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Derives the short names a company is called in headlines:
 * "Lloyds Banking Group plc" -> "Lloyds Banking Group", "Lloyds Banking", "Lloyds".
 */
final class CompanyNames {

    /** Legal-form suffixes that never appear in headlines. */
    private static final Pattern LEGAL_SUFFIX = Pattern.compile(
            "(?i)[,\\s]+(public limited company|plc|p\\.l\\.c|limited|ltd|inc|incorporated|corp|corporation|"
                    + "co|company|llc|n\\.?v|s\\.?a|ag|se|class [a-z]|the)\\.?$");
    /** Descriptive suffixes that headlines often drop ("Vodafone Group" -> "Vodafone"). */
    private static final Pattern DESCRIPTIVE_SUFFIX = Pattern.compile("(?i)\\s+(group|holdings?)$");
    private static final Pattern DOT_COM = Pattern.compile("(?i)\\.com$");

    /** Words too generic to stand alone as a company name in a headline. */
    private static final Set<String> GENERIC_WORDS = Set.of(
            "the", "general", "american", "united", "first", "national", "international", "global",
            "royal", "bank", "new", "advanced", "applied", "digital", "energy", "health", "capital",
            "british", "imperial", "standard", "legal", "london", "scottish", "anglo", "associated",
            "next", "games", "land", "smith", "great", "big", "best", "future", "city");

    private CompanyNames() {
    }

    static List<String> aliasesFor(String legalName) {
        String original = legalName.trim();
        Set<String> aliases = new LinkedHashSet<>();

        String withoutLegal = stripRepeatedly(original, LEGAL_SUFFIX);
        aliases.add(withoutLegal);

        String withoutDescriptive = stripRepeatedly(stripRepeatedly(withoutLegal, DESCRIPTIVE_SUFFIX), LEGAL_SUFFIX);
        aliases.add(withoutDescriptive);

        String noDotCom = DOT_COM.matcher(withoutDescriptive).replaceAll("");
        aliases.add(noDotCom);

        String[] words = noDotCom.split("\\s+");
        if (words.length > 1 && words[0].length() >= 4) {
            aliases.add(words[0]);
        }

        aliases.remove(original);
        aliases.removeIf(a -> a.isBlank() || GENERIC_WORDS.contains(a.toLowerCase(Locale.ROOT)));
        return List.copyOf(aliases);
    }

    private static String stripRepeatedly(String name, Pattern suffix) {
        String previous;
        String current = name;
        do {
            previous = current;
            current = suffix.matcher(current).replaceAll("").trim();
        } while (!current.equals(previous) && !current.isEmpty());
        return current.isEmpty() ? previous : current;
    }
}
