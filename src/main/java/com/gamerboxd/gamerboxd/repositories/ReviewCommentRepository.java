package com.gamerboxd.gamerboxd.repositories;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.gamerboxd.gamerboxd.models.ReviewComment;

public interface ReviewCommentRepository extends JpaRepository<ReviewComment, Integer> {
    List<ReviewComment> findByReviewIdOrderByCreatedAtAsc(int reviewId);

    long countByReviewId(int reviewId);

    // One row per commented review: [reviewId, commentCount]
    @Query("select c.review.id, count(c) from ReviewComment c where c.review.id in :reviewIds group by c.review.id")
    List<Object[]> countByReviewIds(@Param("reviewIds") Collection<Integer> reviewIds);

    // Games whose reviews this user commented on, most recent first
    @Query("select c.review.gameId from ReviewComment c where c.user.id = :userId group by c.review.gameId order by max(c.createdAt) desc")
    List<Integer> findRecentGameIdsByUserId(@Param("userId") int userId, Pageable page);

    // Trending: one row per game, [gameId, commentCount], comments on public reviews since a time
    @Query("select c.review.gameId, count(c) from ReviewComment c where c.createdAt >= :since and (c.review.user.privacy is null or c.review.user.privacy <> com.gamerboxd.gamerboxd.models.UserPrivacy.PRIVATE) group by c.review.gameId order by count(c) desc")
    List<Object[]> countRecentByGame(@Param("since") LocalDateTime since, Pageable page);

    @Transactional
    void deleteByReviewId(int reviewId);

    void deleteByUserId(int userId);

    // Comments left by anyone on this user's reviews
    void deleteByReviewUserId(int userId);
}
