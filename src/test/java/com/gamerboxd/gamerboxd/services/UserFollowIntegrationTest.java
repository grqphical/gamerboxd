package com.gamerboxd.gamerboxd.services;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.repositories.RememberMeTokenRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;
import com.gamerboxd.gamerboxd.repositories.UserFollowRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;

@SpringBootTest
@ActiveProfiles("test")
class UserFollowIntegrationTest {
    @Autowired private UserService userService;
    @Autowired private UserFollowService userFollowService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserFollowRepository userFollowRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ReviewLikeRepository reviewLikeRepository;
    @Autowired private ReviewCommentRepository reviewCommentRepository;
    @Autowired private RememberMeTokenRepository tokenRepository;

    private User john;
    private User olivia;

    @BeforeEach
    void setUp() {
        userFollowRepository.deleteAll();
        reviewCommentRepository.deleteAll();
        reviewLikeRepository.deleteAll();
        reviewRepository.deleteAll();
        tokenRepository.deleteAll();
        userRepository.deleteAll();

        john = userService.register("john", "john@gmail.com", "password123");
        olivia = userService.register("olivia", "olivia@gmail.com", "password123");
    }

    @Test
    void follow_thenUnfollow_updatesCounts() {
        assertThat(userFollowService.toggleFollow(john.getId(), olivia.getId())).isTrue();
        assertThat(userFollowService.getFollowCount(olivia.getId())).isEqualTo(1);
        assertThat(userFollowService.isFollowing(john.getId(), olivia.getId())).isTrue();

        assertThat(userFollowService.toggleFollow(john.getId(), olivia.getId())).isFalse();
        assertThat(userFollowService.getFollowCount(olivia.getId())).isZero();
    }

    @Test
    void deleteUser_withFollowsInBothDirections_succeeds() {
        userFollowService.toggleFollow(john.getId(), olivia.getId());
        userFollowService.toggleFollow(olivia.getId(), john.getId());

        userService.deleteUser(john.getId());

        assertThat(userRepository.findById(john.getId())).isEmpty();
        assertThat(userFollowService.getFollowCount(olivia.getId())).isZero();
        assertThat(userFollowService.getFollowingCount(olivia.getId())).isZero();
    }

    @Test
    void becomingPrivate_removesExistingFollowers() {
        userFollowService.toggleFollow(john.getId(), olivia.getId());

        User fresh = userRepository.findById(olivia.getId()).orElseThrow();
        userService.updateSettings(fresh, "olivia", "olivia@gmail.com", "", "private", "", "");

        assertThat(userFollowService.getFollowCount(olivia.getId())).isZero();
        assertThat(userFollowService.getFollowers(olivia.getId(), true)).isEmpty();
    }
}
