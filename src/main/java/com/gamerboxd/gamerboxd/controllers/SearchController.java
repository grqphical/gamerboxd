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

@Controller
public class SearchController {
    private final GameService gameService;

    public SearchController(GameService gameService) {
        this.gameService = gameService;
    }

    @GetMapping("/search")
    public String search(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "relevance") String sortingMethod, // Relevance, Rating, Release, Popularity
            @RequestParam(defaultValue = "ascending") String sortOrder, // ascending, descending
            @RequestParam(required = false) List<String> genreFilters, // List of genres to filter by
            Model model) {

        String query = q.trim();

        final int searchLimit = 500; // search page would still show a maximum of 7x3 games per page
        // an empty search would still spend an IGDB request
        List<Game> results = query.isEmpty()
                ? List.of()
                : gameService.getSearchResultsByName(query, searchLimit);


        final boolean isAscending = sortOrder.equals("ascending");
        List<Game> sortedResults;
        switch (sortingMethod) {
            case "rating"     -> sortedResults = gameService.sortByRating(results, isAscending);
            case "release"    -> sortedResults = gameService.sortByReleaseDate(results, isAscending);
            case "popularity" -> sortedResults = gameService.sortByPopularity(results, isAscending);
            default           -> sortedResults = results;
        }

        List<Game> filteredResults;
        if (genreFilters != null) {
            filteredResults = gameService.filterByGenre(sortedResults, genreFilters);
        } else {
            filteredResults = sortedResults;
        }

        model.addAttribute("currentUser", currentUser);
        model.addAttribute("query", query);
        model.addAttribute("results", filteredResults);
        return "search";
    }
}
