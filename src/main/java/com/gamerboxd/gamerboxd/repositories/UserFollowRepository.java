package com.gamerboxd.gamerboxd.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gamerboxd.gamerboxd.models.UserFollow;

import jakarta.transaction.Transactional;

public interface UserFollowRepository extends JpaRepository<UserFollow, Integer>{
    long countByFollowedUserId(int followedUserId);

    long countByFollowingUserId(int followingUserId);

    boolean existsByFollowedUserIdAndFollowingUserId(int followedUserId, int followingUserId);

    Optional<UserFollow> findByFollowedUserIdAndFollowingUserId(int followedUserId, int followingUserId);

    @Transactional 
    void deleteByFollowedUserId(int followedUserId);
    @Transactional 
    void deleteByFollowingUserId(int followingUserId);
}
