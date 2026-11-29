package com.gamerboxd.gamerboxd.controllers;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.gamerboxd.gamerboxd.models.AuthenticatedUser;
import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.services.GameService;
import com.gamerboxd.gamerboxd.services.UserService;

@Controller
public class SearchController {
    private final GameService gameService;
    private final UserService userService;

    public SearchController(GameService gameService, UserService userService) {
        this.gameService = gameService;
        this.userService = userService;
    }

    @GetMapping("/search/games")
    public String searchGames(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "") String q,          // query: Search query
            @RequestParam(defaultValue = "relevance") String s, // sorting methods: Relevance, Rating, Release, Popularity
            @RequestParam(defaultValue = "false") boolean o,    // order: true = ascending,  false = descending
            @RequestParam(required = false) List<String> g,     // genres: List of genres to filter by.
            @RequestParam(defaultValue = "false") boolean m,    // maturity: Whether or not to filter out mature content.
            Model model) {

        String query = q.trim();

        final int searchLimit = 500; // search page would still show a maximum of 7x3 games per page
        // an empty search would still spend an IGDB request
        List<Game> results = query.isEmpty()
                ? List.of()
                : gameService.getSearchResultsByName(query, searchLimit);


        final boolean isAscending = o;
        List<Game> sortedResults;
        switch (s) {
            case "rating"     -> sortedResults = gameService.sortByRating(results, isAscending);
            case "release"    -> sortedResults = gameService.sortByReleaseDate(results, isAscending);
            case "popularity" -> sortedResults = gameService.sortByPopularity(results, isAscending);
            default           -> sortedResults = results;
        }

        List<Game> filteredResults;
        if (g != null) {
            filteredResults = gameService.filterByGenre(sortedResults, g);
        } else {
            filteredResults = sortedResults;
        }

        if (m) {
            filteredResults = gameService.removeMatureGames(filteredResults);
        }

        model.addAttribute("type", "games");
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("query", query);
        model.addAttribute("results", filteredResults);
        return "search";
    }

    @GetMapping("/search/users")
    public String searchUsers(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "") String q, 
            Model model) {

        model.addAttribute("type", "users");
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("query", q);
        model.addAttribute("results", q.isBlank() ? List.of() : userService.searchUsers(q));
        return "search";
    }
}
