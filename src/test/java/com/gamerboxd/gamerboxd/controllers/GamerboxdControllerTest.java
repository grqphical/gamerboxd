package com.gamerboxd.gamerboxd.controllers;

import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.gamerboxd.gamerboxd.models.AuthenticatedUser;
import com.gamerboxd.gamerboxd.models.Review;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.models.UserRole;
import com.gamerboxd.gamerboxd.services.FeedService;
import com.gamerboxd.gamerboxd.services.GameService;
import com.gamerboxd.gamerboxd.services.HomeGamesService;
import com.gamerboxd.gamerboxd.services.NotificationService;
import com.gamerboxd.gamerboxd.services.ReviewCommentService;
import com.gamerboxd.gamerboxd.services.ReviewLikeService;

public class GamerboxdControllerTest {
    private FeedService feedService;
    private GameService gameService;
    private HomeGamesService homeGamesService;
    private ReviewLikeService reviewLikeService;
    private ReviewCommentService reviewCommentService;
    private NotificationService notificationService;
    private MockMvc mockMvc;

    private final User john = new User(1, "john", "john@gmail.com", "pw", UserRole.USER);
    private final User olivia = new User(2, "olivia", "olivia@gmail.com", "pw", UserRole.USER);

    @BeforeEach
    void setUp() {
        feedService = mock(FeedService.class);
        gameService = mock(GameService.class);
        homeGamesService = mock(HomeGamesService.class);
        reviewLikeService = mock(ReviewLikeService.class);
        reviewCommentService = mock(ReviewCommentService.class);
        notificationService = mock(NotificationService.class);

        mockMvc = MockMvcBuilders.standaloneSetup(
                new GamerboxdController(feedService, gameService, homeGamesService, reviewLikeService, reviewCommentService, notificationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();

        AuthenticatedUser principal = new AuthenticatedUser(john);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void list_showsReviews() throws Exception {
        List<Review> reviews = List.of(
                new Review(john, 113112, 5, "Great"),
                new Review(olivia, 26226, 4, "Tough but fun"));
        Mockito.when(feedService.forYou(1, Set.of())).thenReturn(new FeedService.Feed(reviews, Map.of(), false));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attribute("reviews", reviews));
    }

    private List<Review> twoReviews() {
        Review r1 = new Review(john, 113112, 5, "Great");
        r1.setId(10);
        Review r2 = new Review(olivia, 26226, 4, "Fun");
        r2.setId(11);
        return List.of(r1, r2);
    }

    @Test
    void index_includesLikeCountsCommentCountsAndLikedIds() throws Exception {
        when(feedService.forYou(1, Set.of())).thenReturn(new FeedService.Feed(twoReviews(), Map.of(), false));
        when(reviewLikeService.getLikeCounts(List.of(10, 11))).thenReturn(Map.of(10, 2L));
        when(reviewCommentService.getCommentCounts(List.of(10, 11))).thenReturn(Map.of(10, 3L, 11, 1L));
        when(reviewLikeService.getLikedReviewIds(List.of(10, 11), 1)).thenReturn(Set.of(11));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attribute("likeCounts", Map.of(10, 2L)))
                .andExpect(model().attribute("commentCounts", Map.of(10, 3L, 11, 1L)))
                .andExpect(model().attribute("likedIds", Set.of(11)));
    }

    @Test
    void index_loggedOut_hasNoLikedIdsAndSkipsLookup() throws Exception {
        SecurityContextHolder.clearContext();
        when(feedService.forYou(null, Set.of())).thenReturn(new FeedService.Feed(twoReviews(), Map.of(), false));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("likedIds", Set.of()));

        verify(reviewLikeService, never()).getLikedReviewIds(anyCollection(), anyInt());
    }

    @Test
    void index_followingTab_usesFollowingFeed() throws Exception {
        List<Review> reviews = twoReviews();
        when(feedService.following(1, null)).thenReturn(new FeedService.Feed(reviews, Map.of(), true));

        mockMvc.perform(get("/").param("feed", "following"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("feed", "following"))
                .andExpect(model().attribute("reviews", reviews))
                .andExpect(model().attribute("nextQuery", "feed=following&before=" + reviews.get(1).getCreatedAt()));

        verify(feedService, never()).forYou(anyInt(), anySet());
    }

    @Test
    void feedPage_forYou_passesSeenAndAddsThisPageToNext() throws Exception {
        when(feedService.forYou(1, Set.of(5, 6))).thenReturn(new FeedService.Feed(twoReviews(), Map.of(), true));

        mockMvc.perform(get("/feed").param("seen", "5,6"))
                .andExpect(status().isOk())
                .andExpect(view().name("index :: feedPage"))
                .andExpect(model().attribute("nextQuery", "seen=5,6,10,11"));
    }

    @Test
    void feedPage_lastPage_hasNoNext() throws Exception {
        when(feedService.forYou(1, Set.of(5))).thenReturn(new FeedService.Feed(twoReviews(), Map.of(), false));

        mockMvc.perform(get("/feed").param("seen", "5"))
                .andExpect(model().attribute("nextQuery", (Object) null));
    }
}
