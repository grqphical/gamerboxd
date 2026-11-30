package com.gamerboxd.gamerboxd.utilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SearchTermNormalizerTest {

    @ParameterizedTest
    @ValueSource(strings = { "", " ", "a", "I" })
    void normalize_invalidInput_returnsEmpty(String raw) {
        assertTrue(SearchTermNormalizer.normalize(raw).isEmpty());
    }

    @Test
    void normalize_null_returnsEmpty() {
        assertTrue(SearchTermNormalizer.normalize(null).isEmpty());
    }

    @Test
    void normalize_plainTerm_returnsLowercased() {
        assertEquals("halo", SearchTermNormalizer.normalize("HALO").orElseThrow());
    }

    @Test
    void normalize_trimsAndCollapsesWhitespace() {
        assertEquals("spaced out", SearchTermNormalizer.normalize("  spaced    out  ").orElseThrow());
    }

    @Test
    void normalize_removesTrademarkSymbols() {
        assertEquals("mario", SearchTermNormalizer.normalize("™Mario™").orElseThrow());
    }

    @Test
    void normalize_removesDiacritics() {
        assertEquals("pokemon", SearchTermNormalizer.normalize("pokémon").orElseThrow());
    }

    @Test
    void normalize_removesApostrophes() {
        assertEquals("assassins creed", SearchTermNormalizer.normalize("assassin's creed").orElseThrow());
    }

    @Test
    void normalize_removesLeadingStopWords() {
        assertEquals("legend of zelda", SearchTermNormalizer.normalize("The Legend of Zelda").orElseThrow());
    }

    @Test
    void normalize_keepsNonLeadingStopWords() {
        // "of" is a stop word but only leading ones are stripped
        assertEquals("call of duty", SearchTermNormalizer.normalize("call of duty").orElseThrow());
    }

    @Test
    void normalize_keepsLoneStopWord() {
        // A lone stop word may be the start of a real word, so it is kept
        assertEquals("to", SearchTermNormalizer.normalize("to").orElseThrow());
    }

    @Test
    void normalize_tooLong_returnsEmpty() {
        String tooLong = "a".repeat(SearchTermNormalizer.MAX_LENGTH + 1);
        assertTrue(SearchTermNormalizer.normalize(tooLong).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\\", "%", "_" })
    void escapeLike_escapesSqlWildcards(String wildcard) {
        assertEquals("\\" + wildcard, SearchTermNormalizer.escapeLike(wildcard));
    }

    @Test
    void escapeLike_plainTerm_unchanged() {
        assertEquals("halo", SearchTermNormalizer.escapeLike("halo"));
    }
}
