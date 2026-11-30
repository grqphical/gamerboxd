package com.gamerboxd.gamerboxd.controllers;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import com.gamerboxd.gamerboxd.models.AuthenticatedUser;
import com.gamerboxd.gamerboxd.services.FeedService;
import com.gamerboxd.gamerboxd.services.GameService;
import com.gamerboxd.gamerboxd.services.HomeGamesService;
import com.gamerboxd.gamerboxd.services.NotificationService;
import com.gamerboxd.gamerboxd.services.ReviewCommentService;
import com.gamerboxd.gamerboxd.services.ReviewLikeService;
import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.models.Review;

@Controller
public class GamerboxdController {
    private final FeedService feedService;
    private final GameService gameService;
    private final HomeGamesService homeGamesService;
    private final ReviewLikeService reviewLikeService;
    private final ReviewCommentService reviewCommentService;
    private final NotificationService notificationService;

    public GamerboxdController(FeedService feedService,
            GameService gameService,
            HomeGamesService homeGamesService,
            ReviewLikeService reviewLikeService,
            ReviewCommentService reviewCommentService,
            NotificationService notificationService) {
        this.feedService = feedService;
        this.gameService = gameService;
        this.homeGamesService = homeGamesService;
        this.reviewLikeService = reviewLikeService;
        this.reviewCommentService = reviewCommentService;
        this.notificationService = notificationService;
    }

    @GetMapping("/")
    public String index(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "for-you") String feed,
            @RequestParam(required = false) Set<Integer> seen,
            @RequestParam(required = false) Instant before, Model model) {
        addFeedPage(currentUser, feed, seen, before, model);
        model.addAttribute("trendingGames", homeGamesService.getTrending());
        model.addAttribute("newReleases", homeGamesService.getNewReleases());
        model.addAttribute("currentUser", currentUser);
        if (currentUser == null) { // only the signed-out hero shows the collage
            model.addAttribute("collageGames", gameService.getCollageTiles());
        }
        if (currentUser != null)
            model.addAttribute("notificationCount",
                    notificationService.getUserNotificationUnreadCount(currentUser.getId()));

        return "index";
    }

    /** The next page of the feed, for the "Load more" button. */
    @GetMapping("/feed")
    public String feedPage(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "for-you") String feed,
            @RequestParam(required = false) Set<Integer> seen,
            @RequestParam(required = false) Instant before, Model model) {
        addFeedPage(currentUser, feed, seen, before, model);
        model.addAttribute("currentUser", currentUser);
        return "index :: feedPage";
    }

    private void addFeedPage(AuthenticatedUser currentUser, String feed, Set<Integer> seen, Instant before,
            Model model) {
        boolean following = currentUser != null && feed.equals("following");
        FeedService.Feed page = following
                ? feedService.following(currentUser.getId(), before)
                : feedService.forYou(currentUser == null ? null : currentUser.getId(),
                        seen == null ? Set.of() : seen);
        List<Review> reviews = page.reviews();
        List<Integer> reviewIds = reviews.stream().map(Review::getId).toList();
        List<Integer> gameIds = reviews.stream().map(Review::getGameId).toList();

        model.addAttribute("feed", following ? "following" : "for-you");
        model.addAttribute("reviews", reviews);
        model.addAttribute("feedReasons", page.reasons());
        model.addAttribute("nextQuery", page.hasMore() ? nextQuery(following, reviews, seen) : null);
        model.addAttribute("reviewGames", gameService.getGamesByIDs(gameIds)); // covers and names for the feed
        model.addAttribute("likeCounts", reviewLikeService.getLikeCounts(reviewIds));
        model.addAttribute("commentCounts", reviewCommentService.getCommentCounts(reviewIds));
        model.addAttribute("likedIds", currentUser == null
                ? Set.<Integer>of()
                : reviewLikeService.getLikedReviewIds(reviewIds, currentUser.getId()));
    }

    /** Following pages by time; For you pages by the ids already shown, since its order shifts. */
    private static String nextQuery(boolean following, List<Review> reviews, Set<Integer> seen) {
        UriComponentsBuilder query = UriComponentsBuilder.newInstance();
        if (following) {
            query.queryParam("feed", "following")
                    .queryParam("before", reviews.get(reviews.size() - 1).getCreatedAt());
        } else {
            Set<Integer> shown = new LinkedHashSet<>(seen == null ? Set.of() : seen);
            reviews.forEach(r -> shown.add(r.getId()));
            query.queryParam("seen", shown.stream().map(String::valueOf).collect(Collectors.joining(",")));
        }
        return query.encode().build().getQuery();
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    /** Purely for manual game database/cache testing */
    @GetMapping("/IGDBtest/{id}")
    public String IGDBtest(@PathVariable int id) {
        Optional<Game> game = gameService.getGameByID(id);
        if (game.isPresent() == false) {
            System.out.println("ID does not match an existing IGDB game");
        }
        return "redirect:/";
    }

}
