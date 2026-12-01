package com.gamerboxd.gamerboxd.repositories;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import com.gamerboxd.gamerboxd.models.Review;

public interface ReviewRepository extends JpaRepository<Review, Integer> {
    // The entity graphs load each review's author in the same query instead of one query per author

    // Get all reviews in order of createdAt (newest first)
    @EntityGraph(attributePaths = "user")
    List<Review> findAllByOrderByCreatedAtDesc();

    // Get a user's reviews in order of createdAt (newest first)
    @EntityGraph(attributePaths = "user")
    List<Review> findAllByUserIdOrderByCreatedAtDesc(int userId);

    // Get a game's reviews in order of createdAt (newest first) 
    @EntityGraph(attributePaths = "user")
    List<Review> findAllByGameIdOrderByCreatedAtDesc(int gameId);

    // Feed sources
    @EntityGraph(attributePaths = "user")
    List<Review> findByUserIdInOrderByCreatedAtDesc(Collection<Integer> userIds, Pageable page);

    @EntityGraph(attributePaths = "user")
    List<Review> findByUserIdInAndCreatedAtBeforeOrderByCreatedAtDesc(Collection<Integer> userIds, Instant before,
            Pageable page);

    // Feed fallback once the ranked pool runs out: public reviews by others, newest first
    @EntityGraph(attributePaths = "user")
    @Query("select r from Review r where r.id not in :excluded and r.user.id <> :userId and (r.user.privacy is null or r.user.privacy <> com.gamerboxd.gamerboxd.models.UserPrivacy.PRIVATE) order by r.createdAt desc")
    List<Review> findOlderForFeed(@Param("excluded") Collection<Integer> excluded, @Param("userId") int userId,
            Pageable page);

    @EntityGraph(attributePaths = "user")
    List<Review> findByGameIdInOrderByCreatedAtDesc(Collection<Integer> gameIds, Pageable page);

    @EntityGraph(attributePaths = "user")
    List<Review> findByCreatedAtAfterOrderByCreatedAtDesc(Instant since, Pageable page);

    // Games this user reviewed, most recent first
    @Query("select r.gameId from Review r where r.user.id = :userId group by r.gameId order by max(r.createdAt) desc")
    List<Integer> findRecentGameIdsByUserId(@Param("userId") int userId, Pageable page);

    // Trending: one row per game, [gameId, reviewCount], public reviews since a time
    @Query("select r.gameId, count(r) from Review r where r.createdAt >= :since and (r.user.privacy is null or r.user.privacy <> com.gamerboxd.gamerboxd.models.UserPrivacy.PRIVATE) group by r.gameId order by count(r) desc")
    List<Object[]> countRecentByGame(@Param("since") Instant since, Pageable page);
}
