package app.newstracker.company;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Derives the short names a company is called in headlines ("Apple Inc." -> "Apple"). */
final class CompanyNames {

    private static final Pattern LEGAL_SUFFIX = Pattern.compile(
            "(?i)[,\\s]+(inc|incorporated|corp|corporation|co|company|ltd|limited|plc|n\\.?v|s\\.?a|ag|se|"
                    + "holdings?|group|class [a-z]|the)\\.?$");
    private static final Pattern DOT_COM = Pattern.compile("(?i)\\.com$");

    /** First words too generic to stand alone as a company name. */
    private static final Set<String> GENERIC_FIRST_WORDS = Set.of(
            "the", "general", "american", "united", "first", "national", "international", "global",
            "royal", "bank", "new", "advanced", "applied", "digital", "energy", "health", "capital");

    private CompanyNames() {
    }

    static List<String> aliasesFor(String legalName) {
        Set<String> aliases = new LinkedHashSet<>();
        String base = stripSuffixes(legalName.trim());
        if (!base.isBlank() && !base.equalsIgnoreCase(legalName.trim())) {
            aliases.add(base);
        }
        String noDotCom = DOT_COM.matcher(base).replaceAll("");
        if (!noDotCom.equals(base)) {
            aliases.add(noDotCom);
        }
        String[] words = noDotCom.split("\\s+");
        if (words.length > 1 && words[0].length() >= 4
                && !GENERIC_FIRST_WORDS.contains(words[0].toLowerCase(Locale.ROOT))) {
            aliases.add(words[0]);
        }
        return List.copyOf(aliases);
    }

    private static String stripSuffixes(String name) {
        String previous;
        String current = name;
        do {
            previous = current;
            current = LEGAL_SUFFIX.matcher(current).replaceAll("").trim();
        } while (!current.equals(previous));
        return current;
    }
}
