package com.gamerboxd.gamerboxd.utilities;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalized terms contain only a-z, 0-9 and single spaces between words,
 * with leading stop words removed.
 */
public final class SearchTermNormalizer {

    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 100;

    // Removed from the START of a term only. Edit this list to taste.
    private static final Set<String> LEADING_STOP_WORDS = Set.of(
            "a", "an", "the", "and", "or", "of", "to", "in", "on", "at", "for", "with", "by");

    private static final Pattern TRADEMARK_SYMBOLS = Pattern.compile("[™®©]");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern APOSTROPHES = Pattern.compile("['’‘`´]");
    private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    private SearchTermNormalizer() {
    }

    /**
     * @return the normalized term, or empty if the input is null, too short, or too
     *         long after normalization.
     */
    public static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }

        String s = TRADEMARK_SYMBOLS.matcher(raw).replaceAll("");

        s = Normalizer.normalize(s, Normalizer.Form.NFKD); // split accents, fold compat chars
        s = DIACRITICS.matcher(s).replaceAll(""); // "pokémon" -> "pokemon"
        s = s.toLowerCase(Locale.ROOT);
        s = APOSTROPHES.matcher(s).replaceAll(""); // "assassin's" -> "assassins"
        s = NOT_ALPHANUMERIC.matcher(s).replaceAll(" "); // everything else becomes a separator
        s = s.trim();
        s = stripLeadingStopWords(s); // "the legend of zelda" -> "legend of zelda"

        if (s.length() < MIN_LENGTH || s.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        return Optional.of(s);
    }

    /**
     * Drops stop words from the front of the term, but never the last word. A lone
     * stop word may be the half-typed start of a real word ("the" -> "theme",
     * "to" -> "tomb"), so it is kept until more text follows.
     */
    private static String stripLeadingStopWords(String s) {
        String[] words = s.split(" ");
        int start = 0;
        while (start < words.length - 1 && LEADING_STOP_WORDS.contains(words[start])) {
            start++;
        }
        return start == 0 ? s : String.join(" ", Arrays.copyOfRange(words, start, words.length));
    }

    /**
     * Escapes LIKE wildcards so input is matched literally. Normalized terms can no
     * longer contain %, _ or \, so this is now a harmless safeguard.
     */
    public static String escapeLike(String normalized) {
        return normalized
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}