package com.gamerboxd.gamerboxd.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.models.Review;
import com.gamerboxd.gamerboxd.models.ReviewLike;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.models.UserPrivacy;
import com.gamerboxd.gamerboxd.repositories.GameRepository;
import com.gamerboxd.gamerboxd.repositories.RememberMeTokenRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;

@SpringBootTest
@ActiveProfiles("test")
class HomeGamesServiceTest {
    private static final List<Integer> GAME_IDS = List.of(901, 902, 903);

    @Autowired private HomeGamesService homeGamesService;
    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private GameRepository gameRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ReviewLikeRepository reviewLikeRepository;
    @Autowired private ReviewCommentRepository reviewCommentRepository;
    @Autowired private RememberMeTokenRepository tokenRepository;

    private User ana;
    private User ben;

    @BeforeEach
    void setUp() {
        clear();
        // Cached rows, so the test never asks IGDB
        for (int id : GAME_IDS)
            gameRepository.save(game(id, null));
        ana = userService.register("ana", "ana@gmail.com", "password123");
        ben = userService.register("ben", "ben@gmail.com", "password123");
    }

    @AfterEach
    void clear() {
        reviewCommentRepository.deleteAll();
        reviewLikeRepository.deleteAll();
        reviewRepository.deleteAll();
        tokenRepository.deleteAll();
        userRepository.deleteAll();
        gameRepository.deleteAllById(GAME_IDS);
    }

    private static Game game(int id, String releaseDate) {
        return new Game(id, "Game " + id, null, releaseDate, null, 0, null, List.of(), List.of(), List.of(), null,
                List.of());
    }

    private Review review(User user, int gameId, int daysAgo) {
        Review r = new Review(user, gameId, 4, "Good");
        r.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        return reviewRepository.save(r);
    }

    @Test
    void trending_ranksByRecentActivity() {
        review(ana, 901, 1);
        Review liked = review(ana, 902, 1);
        review(ben, 902, 2);
        reviewLikeRepository.save(new ReviewLike(liked, ben));
        review(ben, 903, 30); // too old to count

        assertThat(homeGamesService.getTrending()).extracting(Game::getId).containsExactly(902, 901);
    }

    @Test
    void trending_ignoresPrivateAccounts() {
        ana.setPrivacy(UserPrivacy.PRIVATE);
        userRepository.save(ana);
        review(ana, 901, 1);

        assertThat(homeGamesService.getTrending()).isEmpty();
    }

    @Test
    void newReleases_sortsNewestFirstAndCaches() {
        IGDBService igdb = mock(IGDBService.class);
        Game older = game(1, "2026-10-01");
        Game newer = game(2, "2026-11-20");
        when(igdb.getNewReleases(anyInt(), anyInt())).thenReturn(List.of(older, newer));
        HomeGamesService service = new HomeGamesService(null, null, null, null, igdb);

        assertThat(service.getNewReleases()).containsExactly(newer, older);
        service.getNewReleases();
        verify(igdb, times(1)).getNewReleases(anyInt(), anyInt());
    }

    @Test
    void newReleases_igdbDown_returnsEmpty() {
        IGDBService igdb = mock(IGDBService.class);
        when(igdb.getNewReleases(anyInt(), anyInt())).thenThrow(new RuntimeException("down"));

        assertThat(new HomeGamesService(null, null, null, null, igdb).getNewReleases()).isEmpty();
    }
}
