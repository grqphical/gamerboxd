package com.gamerboxd.gamerboxd.services;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.gamerboxd.gamerboxd.models.Review;
import com.gamerboxd.gamerboxd.models.ReviewLike;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.models.UserFollow;
import com.gamerboxd.gamerboxd.models.UserPrivacy;
import com.gamerboxd.gamerboxd.repositories.NotificationRepository;
import com.gamerboxd.gamerboxd.repositories.RememberMeTokenRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewCommentRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewLikeRepository;
import com.gamerboxd.gamerboxd.repositories.ReviewRepository;
import com.gamerboxd.gamerboxd.repositories.UserFollowRepository;
import com.gamerboxd.gamerboxd.repositories.UserRepository;
import com.gamerboxd.gamerboxd.services.FeedService.Reason;

@SpringBootTest
@ActiveProfiles("test")
class FeedServiceTest {
    @Autowired private FeedService feedService;
    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserFollowRepository userFollowRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ReviewLikeRepository reviewLikeRepository;
    @Autowired private ReviewCommentRepository reviewCommentRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private RememberMeTokenRepository tokenRepository;

    private User me;
    private User friend;
    private User stranger;

    @BeforeEach
    void setUp() {
        clear();

        me = userService.register("nova", "nova@gmail.com", "password123");
        friend = userService.register("friend", "friend@gmail.com", "password123");
        stranger = userService.register("stranger", "stranger@gmail.com", "password123");
        userFollowRepository.save(new UserFollow(me, friend));
    }

    // Other suites share this database and don't clear follows
    @AfterEach
    void clear() {
        notificationRepository.deleteAll();
        userFollowRepository.deleteAll();
        reviewCommentRepository.deleteAll();
        reviewLikeRepository.deleteAll();
        reviewRepository.deleteAll();
        tokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    private Review review(User user, int gameId) {
        return reviewRepository.save(new Review(user, gameId, 4, "Good"));
    }

    @Test
    void following_onlyHasFollowedUsers() {
        Review fromFriend = review(friend, 1);
        review(stranger, 2);

        assertThat(feedService.following(me.getId(), null).reviews()).extracting(Review::getId).containsExactly(fromFriend.getId());
    }

    @Test
    void forYou_mixesSourcesAndSkipsOwnReviews() {
        Review fromFriend = review(friend, 1);
        Review mine = review(me, 2);
        Review sameGame = review(stranger, 2);
        Review popular = review(stranger, 3);
        reviewLikeRepository.save(new ReviewLike(popular, friend));

        FeedService.Feed feed = feedService.forYou(me.getId(), Set.of());

        assertThat(feed.reviews()).extracting(Review::getId)
                .contains(fromFriend.getId(), sameGame.getId(), popular.getId())
                .doesNotContain(mine.getId());
        assertThat(feed.reasons().get(fromFriend.getId())).isEqualTo(Reason.FOLLOWING);
        assertThat(feed.reasons().get(sameGame.getId())).isEqualTo(Reason.GAME);
        assertThat(feed.reasons().get(popular.getId())).isEqualTo(Reason.POPULAR);
    }

    @Test
    void forYou_hidesPrivateAccounts() {
        stranger.setPrivacy(UserPrivacy.PRIVATE);
        userRepository.save(stranger);
        Review hidden = review(stranger, 1);

        assertThat(feedService.forYou(null, Set.of()).reviews()).extracting(Review::getId).doesNotContain(hidden.getId());
    }

    @Test
    void following_pagesByTime() {
        for (int i = 0; i < FeedService.FEED_SIZE + 1; i++) {
            Review r = new Review(friend, 1, 4, "Good");
            r.setCreatedAt(Instant.now().minus(i, ChronoUnit.HOURS));
            reviewRepository.save(r);
        }

        FeedService.Feed first = feedService.following(me.getId(), null);
        FeedService.Feed second = feedService.following(me.getId(),
                first.reviews().get(first.reviews().size() - 1).getCreatedAt());

        assertThat(first.reviews()).hasSize(FeedService.FEED_SIZE);
        assertThat(first.hasMore()).isTrue();
        assertThat(second.reviews()).hasSize(1);
        assertThat(second.hasMore()).isFalse();
    }

    @Test
    void forYou_skipsSeenAndFallsBackToOlderReviews() {
        Review fromFriend = review(friend, 1);
        Review old = review(stranger, 9);
        old.setCreatedAt(Instant.now().minus(90, ChronoUnit.DAYS)); // outside every ranked source
        reviewRepository.save(old);

        FeedService.Feed feed = feedService.forYou(me.getId(), Set.of(fromFriend.getId()));

        assertThat(feed.reviews()).extracting(Review::getId).containsExactly(old.getId());
        assertThat(feed.reasons()).doesNotContainKey(old.getId());
        assertThat(feed.hasMore()).isFalse();
    }

    @Test
    void score_prefersFollowedAndEngagedReviews() {
        Instant now = Instant.now();
        Review r = new Review(stranger, 1, 4, "Good");
        r.setCreatedAt(now.minus(1, ChronoUnit.DAYS));

        assertThat(FeedService.score(r, Reason.FOLLOWING, 0, 0, now))
                .isGreaterThan(FeedService.score(r, Reason.POPULAR, 0, 0, now));
        assertThat(FeedService.score(r, Reason.POPULAR, 5, 1, now))
                .isGreaterThan(FeedService.score(r, Reason.POPULAR, 0, 0, now));
    }
}
