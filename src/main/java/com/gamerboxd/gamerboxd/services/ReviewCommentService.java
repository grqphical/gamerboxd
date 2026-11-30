package com.gamerboxd.gamerboxd.services;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.models.Review;
import com.gamerboxd.gamerboxd.models.ReviewComment;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.repositories.GameRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;

@Service
public class ReviewCommentService {
    private static final int MAX_LENGTH = 1000;

    private final ReviewCommentRepository reviewCommentRepository;
    private final ReviewService reviewService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final GameRepository gameRepository;

    public ReviewCommentService(ReviewCommentRepository reviewCommentRepository,
            ReviewService reviewService,
            UserRepository userRepository, NotificationService notificationService, GameRepository gameRepository) {
        this.reviewCommentRepository = reviewCommentRepository;
        this.reviewService = reviewService;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.gameRepository = gameRepository;
    }

    public List<ReviewComment> getComments(int reviewId) {
        return reviewCommentRepository.findByReviewIdOrderByCreatedAtAsc(reviewId);
    }

    public long getCommentCount(int reviewId) {
        return reviewCommentRepository.countByReviewId(reviewId);
    }

    /** Comment count for every given review, including zeros, in a single query. */
    public Map<Integer, Long> getCommentCounts(Collection<Integer> reviewIds) {
        Map<Integer, Long> counts = new HashMap<>();
        if (reviewIds.isEmpty()) {
            return counts;
        }
        reviewIds.forEach(id -> counts.put(id, 0L));
        for (Object[] row : reviewCommentRepository.countByReviewIds(reviewIds)) {
            counts.put((Integer) row[0], (Long) row[1]);
        }
        return counts;
    }

    public ReviewComment add(int reviewId, int userId, String content) {
        Review review = reviewService.getVisibleReview(reviewId, userId);
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Comment can't be empty.");
        }
        if (content.trim().length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Comments are limited to " + MAX_LENGTH + " characters.");
        }

        User user = userRepository.getReferenceById(userId);
        Game game = gameRepository.getReferenceById(review.getGameId());
        notificationService.pushNotification(String.format("New comment on your review for %s", game.getName()),
                String.format("%s said: \"%s\"", user.getUsername(), content), review.getUser());

        return reviewCommentRepository.save(
                new ReviewComment(review, user, content.trim()));
    }

    public void delete(int commentId, int userId) {
        ReviewComment comment = reviewCommentRepository.findById(commentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found."));
        if (comment.getUser().getId() != userId) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own comments.");
        }
        reviewCommentRepository.delete(comment);
    }
}
