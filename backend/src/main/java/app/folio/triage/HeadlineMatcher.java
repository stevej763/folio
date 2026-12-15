package app.folio.triage;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import app.folio.ingest.ArticleKeys;

/**
 * Spots headlines that are all but identical, so they can be grouped without asking the model. It is strict:
 * anything it isn't sure of is left to the model.
 */
final class HeadlineMatcher {

    private static final double MIN_OVERLAP = 0.8;
    /** Short headlines are too generic to judge by their words. */
    private static final int MIN_WORDS = 5;

    private HeadlineMatcher() {
    }

    /** At least 80% of the words in common, and exactly the same numbers ("Q3" is not "Q4"). */
    static boolean sameStory(String a, String b) {
        Set<String> first = words(a);
        Set<String> second = words(b);
        if (first.size() < MIN_WORDS || second.size() < MIN_WORDS || !numbers(first).equals(numbers(second))) {
            return false;
        }
        long shared = first.stream().filter(second::contains).count();
        return (double) shared / (first.size() + second.size() - shared) >= MIN_OVERLAP;
    }

    private static Set<String> words(String title) {
        return Arrays.stream(ArticleKeys.normalizeTitle(title).split(" "))
                .filter(w -> !w.isEmpty())
                .collect(Collectors.toSet());
    }

    private static Set<String> numbers(Set<String> words) {
        return words.stream().filter(w -> w.chars().anyMatch(Character::isDigit)).collect(Collectors.toSet());
    }
}
