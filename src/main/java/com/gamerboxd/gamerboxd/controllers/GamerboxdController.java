package com.gamerboxd.gamerboxd.controllers;

import java.util.Optional;
import java.util.Set;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.gamerboxd.gamerboxd.models.AuthenticatedUser;
import com.gamerboxd.gamerboxd.services.FeedService;
import com.gamerboxd.gamerboxd.services.GameService;
import com.gamerboxd.gamerboxd.services.NotificationService;
import com.gamerboxd.gamerboxd.services.ReviewCommentService;
import com.gamerboxd.gamerboxd.services.ReviewLikeService;
import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.models.Review;

@Controller
public class GamerboxdController {
    private final FeedService feedService;
    private final GameService gameService;
    private final ReviewLikeService reviewLikeService;
    private final ReviewCommentService reviewCommentService;
    private final NotificationService notificationService;

    public GamerboxdController(FeedService feedService,
            GameService gameService,
            ReviewLikeService reviewLikeService,
            ReviewCommentService reviewCommentService,
            NotificationService notificationService) {
        this.feedService = feedService;
        this.gameService = gameService;
        this.reviewLikeService = reviewLikeService;
        this.reviewCommentService = reviewCommentService;
        this.notificationService = notificationService;
    }

    @GetMapping("/")
    public String index(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "for-you") String feed, Model model) {
        boolean following = currentUser != null && feed.equals("following");
        List<Review> reviews;
        if (following) {
            reviews = feedService.following(currentUser.getId());
            model.addAttribute("feedReasons", Map.of());
        } else {
            FeedService.Feed forYou = feedService.forYou(currentUser == null ? null : currentUser.getId());
            reviews = forYou.reviews();
            model.addAttribute("feedReasons", forYou.reasons());
        }
        model.addAttribute("feed", following ? "following" : "for-you");
        List<Integer> reviewIds = reviews.stream().map(Review::getId).toList();
        List<Integer> gameIds = reviews.stream().map(Review::getGameId).toList();

        model.addAttribute("reviews", reviews);
        model.addAttribute("reviewGames", gameService.getGamesByIDs(gameIds)); // covers and names for the feed
        model.addAttribute("currentUser", currentUser);
        if (currentUser == null) { // only the signed-out hero shows the collage
            model.addAttribute("collageGames", gameService.getCollageGames());
        }
        model.addAttribute("likeCounts", reviewLikeService.getLikeCounts(reviewIds));
        model.addAttribute("commentCounts", reviewCommentService.getCommentCounts(reviewIds));
        model.addAttribute("likedIds", currentUser == null
                ? Set.<Integer>of()
                : reviewLikeService.getLikedReviewIds(reviewIds, currentUser.getId()));
        if (currentUser != null)
            model.addAttribute("notificationCount",
                    notificationService.getUserNotificationUnreadCount(currentUser.getId()));

        return "index";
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
