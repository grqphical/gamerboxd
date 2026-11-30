package com.gamerboxd.gamerboxd.services;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.models.Review;
import com.gamerboxd.gamerboxd.models.ReviewLike;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.repositories.GameRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;

@Service
public class ReviewLikeService {
    private final ReviewLikeRepository reviewLikeRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final GameRepository gameRepository;

    public ReviewLikeService(
            ReviewLikeRepository reviewLikeRepository,
            ReviewRepository reviewRepository,
            UserRepository userRepository,
            NotificationService notificationService, GameRepository gameRepository) {
        this.reviewLikeRepository = reviewLikeRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.gameRepository = gameRepository;
    }

    /*
     * Likes the review if not liked yet, otherwise removes the like. Returns true
     * if now liked.
     */
    public boolean toggleLike(int reviewId, int userId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found."));

        Optional<ReviewLike> existing = reviewLikeRepository.findByReviewIdAndUserId(reviewId, userId);
        if (existing.isPresent()) { // like exists
            reviewLikeRepository.delete(existing.get());
            return false;
        }

        User user = userRepository.getReferenceById(userId);
        Game game = gameRepository.getReferenceById(review.getGameId());

        notificationService.pushNotification("New Like on Your Review",
                String.format("%s liked your review for %s.", user.getUsername(), game.getName()), review.getUser());

        reviewLikeRepository.save(new ReviewLike(review, user));
        return true;
    }

    public long getLikeCount(int reviewId) {
        return reviewLikeRepository.countByReviewId(reviewId);
    }

    /** Like count for every given review, including zeros, in a single query. */
    public Map<Integer, Long> getLikeCounts(Collection<Integer> reviewIds) {
        Map<Integer, Long> counts = new HashMap<>();
        if (reviewIds.isEmpty()) {
            return counts;
        }
        reviewIds.forEach(id -> counts.put(id, 0L));
        for (Object[] row : reviewLikeRepository.countByReviewIds(reviewIds)) {
            counts.put((Integer) row[0], (Long) row[1]);
        }
        return counts;
    }

    public Set<Integer> getLikedReviewIds(Collection<Integer> reviewIds, int userId) {
        if (reviewIds.isEmpty()) {
            return Set.of();
        }
        return reviewLikeRepository.findLikedReviewIds(reviewIds, userId);
    }
}
