package com.gamerboxd.gamerboxd.services;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;

/** The game rows on the home page: trending on Gamerboxd and new releases from IGDB. */
@Service
public class HomeGamesService {
    private static final Logger log = LoggerFactory.getLogger(HomeGamesService.class);

    public static final int ROW_SIZE = 8;
    private static final Duration TRENDING_WINDOW = Duration.ofDays(7);
    private static final int NEW_RELEASE_DAYS = 60;
    private static final Duration NEW_RELEASES_TTL = Duration.ofHours(6);

    private final ReviewRepository reviewRepository;
    private final ReviewLikeRepository reviewLikeRepository;
    private final ReviewCommentRepository reviewCommentRepository;
    private final GameService gameService;
    private final IGDBService igdbService;

    // IGDB's answer barely changes during a day, so keep it rather than ask on every page load
    private volatile List<Game> newReleases = List.of();
    private volatile Instant newReleasesFetchedAt = Instant.EPOCH;

    public HomeGamesService(ReviewRepository reviewRepository, ReviewLikeRepository reviewLikeRepository,
            ReviewCommentRepository reviewCommentRepository, GameService gameService, IGDBService igdbService) {
        this.reviewRepository = reviewRepository;
        this.reviewLikeRepository = reviewLikeRepository;
        this.reviewCommentRepository = reviewCommentRepository;
        this.gameService = gameService;
        this.igdbService = igdbService;
    }

    /**
     * Games with the most activity on public reviews this week. A review counts 3,
     * a like or comment on a review counts 1.
     */
    public List<Game> getTrending() {
        Instant since = Instant.now().minus(TRENDING_WINDOW);
        LocalDateTime sinceLocal = LocalDateTime.now().minus(TRENDING_WINDOW);
        Pageable page = Pageable.ofSize(ROW_SIZE * 4);

        Map<Integer, Long> scores = new HashMap<>();
        add(scores, reviewRepository.countRecentByGame(since, page), 3);
        add(scores, reviewLikeRepository.countRecentByGame(sinceLocal, page), 1);
        add(scores, reviewCommentRepository.countRecentByGame(sinceLocal, page), 1);

        List<Integer> top = scores.entrySet().stream()
                .sorted(Map.Entry.<Integer, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(ROW_SIZE)
                .map(Map.Entry::getKey)
                .toList();
        Map<Integer, Game> games = gameService.getGamesByIDs(top);
        return top.stream().map(games::get).filter(g -> g != null).toList();
    }

    /** Notable games released in the last couple of months, newest first. Empty if IGDB is down. */
    public List<Game> getNewReleases() {
        if (Instant.now().isAfter(newReleasesFetchedAt.plus(NEW_RELEASES_TTL))) {
            try {
                newReleases = igdbService.getNewReleases(NEW_RELEASE_DAYS, ROW_SIZE).stream()
                        .sorted(Comparator.comparing(Game::getReleaseDate,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                        .toList();
            } catch (RuntimeException e) {
                log.warn("Couldn't load new releases from IGDB", e);
            }
            // Also after a failure, so a down IGDB isn't hit on every page load
            newReleasesFetchedAt = Instant.now();
        }
        return newReleases;
    }

    private static void add(Map<Integer, Long> scores, List<Object[]> rows, long weight) {
        for (Object[] row : rows)
            scores.merge((Integer) row[0], (Long) row[1] * weight, Long::sum);
    }
}
