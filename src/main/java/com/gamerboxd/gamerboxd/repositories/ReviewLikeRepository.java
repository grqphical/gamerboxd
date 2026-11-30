package com.gamerboxd.gamerboxd.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gamerboxd.gamerboxd.models.ReviewLike;

import jakarta.transaction.Transactional;

public interface ReviewLikeRepository extends JpaRepository<ReviewLike, Integer> {
    long countByReviewId(int reivewId);

    boolean existsByReviewIdAndUserId(int reviewId, int userId);

    // One row per liked review: [reviewId, likeCount]
    @Query("select l.review.id, count(l) from ReviewLike l where l.review.id in :reviewIds group by l.review.id")
    List<Object[]> countByReviewIds(@Param("reviewIds") Collection<Integer> reviewIds);

    @Query("select l.review.id from ReviewLike l where l.user.id = :userId and l.review.id in :reviewIds")
    Set<Integer> findLikedReviewIds(@Param("reviewIds") Collection<Integer> reviewIds, @Param("userId") int userId);

    // Games whose reviews this user liked, most recent first
    @Query("select l.review.gameId from ReviewLike l where l.user.id = :userId group by l.review.gameId order by max(l.createdAt) desc")
    List<Integer> findRecentGameIdsByUserId(@Param("userId") int userId, Pageable page);

    Optional<ReviewLike> findByReviewIdAndUserId(int reviewId, int userId);

    @Transactional
    void deleteByReviewId(int reviewId);

    @Transactional 
    void deleteByUserId(int userId);

    // Likes left by anyone on this user's reviews
    @Transactional
    void deleteByReviewUserId(int userId);
}
