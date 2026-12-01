package com.gamerboxd.gamerboxd.services;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.gamerboxd.gamerboxd.models.Review;
import com.gamerboxd.gamerboxd.models.UserFollow;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;
import com.gamerboxd.gamerboxd.repositories.UserFollowRepository;

/**
 * Builds the home feed. "For you" mixes reviews from followed users, reviews of
 * games the user recently interacted with, and popular reviews from across the
 * platform. "Following" is just followed users, newest first.
 */
@Service
public class FeedService {
    public static final int FEED_SIZE = 30;
    private static final int SOURCE_SIZE = 60;
    private static final int RECENT_GAMES = 20;
    private static final Duration POPULAR_WINDOW = Duration.ofDays(30);

    public enum Reason {
        FOLLOWING("From someone you follow"),
        GAME("On a game you've interacted with"),
        POPULAR("Popular on Gamerboxd");

        private final String label;

        Reason(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    /** One page of the feed. {@code hasMore} is false once there's nothing left to load. */
    public record Feed(List<Review> reviews, Map<Integer, Reason> reasons, boolean hasMore) {
    }

    private final ReviewRepository reviewRepository;
    private final ReviewLikeRepository reviewLikeRepository;
    private final ReviewCommentRepository reviewCommentRepository;
    private final UserFollowRepository userFollowRepository;
    private final ReviewLikeService reviewLikeService;
    private final ReviewCommentService reviewCommentService;

    public FeedService(ReviewRepository reviewRepository, ReviewLikeRepository reviewLikeRepository,
            ReviewCommentRepository reviewCommentRepository, UserFollowRepository userFollowRepository,
            ReviewLikeService reviewLikeService,
            ReviewCommentService reviewCommentService) {
        this.reviewRepository = reviewRepository;
        this.reviewLikeRepository = reviewLikeRepository;
        this.reviewCommentRepository = reviewCommentRepository;
        this.userFollowRepository = userFollowRepository;
        this.reviewLikeService = reviewLikeService;
        this.reviewCommentService = reviewCommentService;
    }

    /**
     * Reviews from users this user follows, newest first. Pass the last shown
     * review's time as {@code before} for the next page, or null for the first.
     */
    public Feed following(int userId, Instant before) {
        Set<Integer> followed = followedIds(userId);
        if (followed.isEmpty())
            return new Feed(List.of(), Map.of(), false);
        List<Review> page = reviewRepository.findByUserIdInAndCreatedAtBeforeOrderByCreatedAtDesc(followed,
                before == null ? Instant.now() : before, Pageable.ofSize(FEED_SIZE));
        return new Feed(visible(page), Map.of(), page.size() == FEED_SIZE);
    }

    /**
     * Personalised feed, or just popular reviews when signed out ({@code userId == null}).
     * {@code seen} holds the reviews already shown; the ranking moves as likes come in,
     * so skipping by id is the only way to page without repeats. Once the ranked pool
     * runs out, it carries on with older public reviews, newest first.
     */
    public Feed forYou(Integer userId, Set<Integer> seen) {
        Map<Integer, Review> candidates = new HashMap<>();
        Map<Integer, Reason> reasons = new HashMap<>();

        // Earlier sources win the reason label, so add the most personal first
        if (userId != null) {
            Set<Integer> followed = followedIds(userId);
            if (!followed.isEmpty())
                add(candidates, reasons, Reason.FOLLOWING,
                        reviewRepository.findByUserIdInOrderByCreatedAtDesc(followed, Pageable.ofSize(SOURCE_SIZE)));

            Set<Integer> games = recentGameIds(userId);
            if (!games.isEmpty())
                add(candidates, reasons, Reason.GAME,
                        reviewRepository.findByGameIdInOrderByCreatedAtDesc(games, Pageable.ofSize(SOURCE_SIZE)));
        }
        add(candidates, reasons, Reason.POPULAR, reviewRepository.findByCreatedAtAfterOrderByCreatedAtDesc(
                Instant.now().minus(POPULAR_WINDOW), Pageable.ofSize(SOURCE_SIZE * 2)));

        // Your own reviews aren't news to you
        if (userId != null)
            candidates.values().removeIf(r -> r.getUser().getId() == userId);
        Set<Integer> pool = new HashSet<>(candidates.keySet());
        candidates.keySet().removeAll(seen);
        List<Review> visible = visible(candidates.values());

        List<Integer> ids = visible.stream().map(Review::getId).toList();
        Map<Integer, Long> likes = reviewLikeService.getLikeCounts(ids);
        Map<Integer, Long> comments = reviewCommentService.getCommentCounts(ids);
        Instant now = Instant.now();

        List<Review> ranked = visible.stream()
                .sorted(Comparator.comparingDouble((Review r) -> -score(r, reasons.get(r.getId()),
                        likes.getOrDefault(r.getId(), 0L), comments.getOrDefault(r.getId(), 0L), now)))
                .limit(FEED_SIZE)
                .collect(Collectors.toCollection(ArrayList::new));

        if (ranked.size() < FEED_SIZE) {
            pool.addAll(seen);
            pool.add(-1); // "not in ()" isn't valid SQL
            ranked.addAll(reviewRepository.findOlderForFeed(pool, userId == null ? -1 : userId,
                    Pageable.ofSize(FEED_SIZE - ranked.size())));
        }
        // A popular review is only worth calling out if it actually has engagement
        reasons.entrySet().removeIf(e -> e.getValue() == Reason.POPULAR
                && likes.getOrDefault(e.getKey(), 0L) + comments.getOrDefault(e.getKey(), 0L) == 0);
        return new Feed(ranked, reasons, ranked.size() == FEED_SIZE);
    }

    /** Source boost + engagement + a recency bonus that halves roughly every 5 days. */
    static double score(Review r, Reason reason, long likes, long comments, Instant now) {
        double boost = switch (reason) {
            case FOLLOWING -> 3;
            case GAME -> 2;
            case POPULAR -> 0;
        };
        double ageDays = Math.max(0, Duration.between(r.getCreatedAt(), now).toHours() / 24.0);
        return boost + Math.log1p(likes + 2 * comments) + 4 * Math.pow(0.5, ageDays / 5);
    }

    private Set<Integer> followedIds(int userId) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (UserFollow f : userFollowRepository.findByFollowingUserIdOrderByCreatedAtDesc(userId))
            ids.add(f.getFollowedUser().getId());
        return ids;
    }

    /** Games the user recently reviewed, liked or commented on. */
    private Set<Integer> recentGameIds(int userId) {
        Pageable page = Pageable.ofSize(RECENT_GAMES);
        Set<Integer> ids = new LinkedHashSet<>();
        ids.addAll(reviewRepository.findRecentGameIdsByUserId(userId, page));
        ids.addAll(reviewLikeRepository.findRecentGameIdsByUserId(userId, page));
        ids.addAll(reviewCommentRepository.findRecentGameIdsByUserId(userId, page));
        return ids;
    }

    private static void add(Map<Integer, Review> candidates, Map<Integer, Reason> reasons, Reason reason,
            List<Review> reviews) {
        for (Review r : reviews) {
            candidates.putIfAbsent(r.getId(), r);
            reasons.putIfAbsent(r.getId(), reason);
        }
    }

    private static List<Review> visible(Collection<Review> reviews) {
        return reviews.stream().filter(r -> !r.getUser().isPrivateAccount()).toList();
    }
}
