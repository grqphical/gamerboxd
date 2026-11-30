package com.gamerboxd.gamerboxd.utilities;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class SearchTermNormalizer {

    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 100;

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cntrl}+");
    private static final Pattern TRADEMARK_SYMBOLS = Pattern.compile("[™®©]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private SearchTermNormalizer() {
    }

    /**
     * @return the normalized term, or empty if the input is null, too short, or too
     *         long.
     */
    public static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }

        String s = Normalizer.normalize(raw, Normalizer.Form.NFKD); // split accents, fold compat chars
        s = DIACRITICS.matcher(s).replaceAll(""); // "pokémon" -> "pokemon"
        s = CONTROL_CHARS.matcher(s).replaceAll(" ");
        s = TRADEMARK_SYMBOLS.matcher(s).replaceAll("");
        s = s.toLowerCase(Locale.ROOT);
        s = WHITESPACE.matcher(s).replaceAll(" ").trim();

        if (s.length() < MIN_LENGTH || s.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        return Optional.of(s);
    }

    /**
     * Escapes LIKE wildcards so user input is matched literally.
     * Use with an explicit ESCAPE '\' clause in the query.
     */
    public static String escapeLike(String normalized) {
        return normalized
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
