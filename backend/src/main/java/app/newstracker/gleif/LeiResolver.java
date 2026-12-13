package app.newstracker.gleif;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import app.newstracker.gleif.GleifClient.LeiRecord;

/**
 * Finds a UK company's LEI from its name. GLEIF needs the exact legal name, and listings say either
 * "PLC" or "Public Limited Company", so both spellings are tried. Duplicate and retired records are
 * skipped in favour of the issued one.
 */
@Component
public class LeiResolver {

    private static final String PLC = " PLC";
    private static final String LONG_FORM = " PUBLIC LIMITED COMPANY";

    private final GleifClient gleif;

    public LeiResolver(GleifClient gleif) {
        this.gleif = gleif;
    }

    public Optional<LeiRecord> resolve(String companyName, String country) {
        for (String name : nameVariants(companyName)) {
            Optional<LeiRecord> best = gleif.findByLegalName(name, country).stream()
                    .filter(r -> "ACTIVE".equals(r.entityStatus()))
                    .filter(r -> "ISSUED".equals(r.registrationStatus()) || "LAPSED".equals(r.registrationStatus()))
                    .min(Comparator.comparing(r -> "ISSUED".equals(r.registrationStatus()) ? 0 : 1));
            if (best.isPresent()) {
                return best;
            }
        }
        return Optional.empty();
    }

    static List<String> nameVariants(String name) {
        String trimmed = name.trim();
        String upper = trimmed.toUpperCase(Locale.ROOT);
        Set<String> variants = new LinkedHashSet<>();
        variants.add(trimmed);
        if (upper.endsWith(PLC)) {
            variants.add(trimmed.substring(0, trimmed.length() - PLC.length()) + " Public Limited Company");
        } else if (upper.endsWith(LONG_FORM)) {
            variants.add(trimmed.substring(0, trimmed.length() - LONG_FORM.length()) + " PLC");
        }
        return new ArrayList<>(variants);
    }
}
