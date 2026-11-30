package com.gamerboxd.gamerboxd.utilities;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.gamerboxd.gamerboxd.models.Game;

class GameSearchRankerTest {
    private static Game game(int id, String name, int ratings) {
        return new Game(id, name, null, null, null, ratings, null, List.of(), List.of(), List.of(), null, List.of());
    }

    private static List<String> rank(String query, Game... games) {
        return GameSearchRanker.rank(query, List.of(games)).stream().map(Game::getName).toList();
    }

    @Test
    void abbreviationsAndNumeralsFindTheRightSequel() {
        assertThat(rank("civ 6",
                game(1, "Sid Meier's Civilization V", 1180),
                game(2, "Sid Meier's Civilization VI", 656),
                game(3, "Sid Meier's Civilization VII", 29)))
                .containsExactly("Sid Meier's Civilization VI");
    }

    @Test
    void popularGameBeatsItsEditions() {
        assertThat(rank("civilization vi",
                game(1, "Sid Meier's Civilization VI: Digital Deluxe Edition", 0),
                game(2, "Sid Meier's Civilization VI", 656)))
                .first().isEqualTo("Sid Meier's Civilization VI");
    }

    @Test
    void acronymsPartialWordsAndTyposMatch() {
        assertThat(GameSearchRanker.match("gta 5", "Grand Theft Auto V")).isGreaterThan(GameSearchRanker.MIN_MATCH);
        assertThat(GameSearchRanker.match("hollow kn", "Hollow Knight")).isGreaterThan(GameSearchRanker.MIN_MATCH);
        assertThat(GameSearchRanker.match("zelda breth of the wild", "The Legend of Zelda: Breath of the Wild"))
                .isGreaterThan(GameSearchRanker.MIN_MATCH);
        assertThat(GameSearchRanker.match("the witcher three", "The Witcher 3: Wild Hunt"))
                .isGreaterThan(GameSearchRanker.MIN_MATCH);
    }

    @Test
    void unrelatedNamesAreDropped() {
        assertThat(rank("gta", game(1, "Ragtag", 0), game(2, "Grand Theft Auto: San Andreas", 4155)))
                .containsExactly("Grand Theft Auto: San Andreas");
    }

    @Test
    void exactTitleBeatsMorePopularSequel() {
        assertThat(rank("portal", game(1, "Portal 2", 3000), game(2, "Portal", 2500)))
                .first().isEqualTo("Portal");
    }
}
