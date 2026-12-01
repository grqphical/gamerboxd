package com.gamerboxd.gamerboxd.controllers;

import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.gamerboxd.gamerboxd.models.AuthenticatedUser;
import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.models.PlaylistSummary;
import com.gamerboxd.gamerboxd.models.User;
import com.gamerboxd.gamerboxd.services.GameService;
import com.gamerboxd.gamerboxd.services.NotificationService;
import com.gamerboxd.gamerboxd.services.UserService;
import com.gamerboxd.gamerboxd.services.PlaylistService;
import com.gamerboxd.gamerboxd.services.SearchSuggestionService;

@Controller
public class SearchController {
    private final GameService gameService;
    private final NotificationService notificationService;
    private final UserService userService;
    private final PlaylistService playlistService;
    private final SearchSuggestionService searchSuggestionService;

    // Reject absurdly long input before doing any work on it.
    private static final int MAX_RAW_LENGTH = 200;

    public SearchController(GameService gameService, NotificationService notificationService, UserService userService,
            PlaylistService playlistService, SearchSuggestionService searchSuggestionService) {
        this.gameService = gameService;
        this.notificationService = notificationService;
        this.userService = userService;
        this.playlistService = playlistService;
        this.searchSuggestionService = searchSuggestionService;
    }

    @GetMapping("/search/games")
    public String searchGames(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "") String q, // query: Search query
            @RequestParam(defaultValue = "relevance") String s, // sorting methods: relevance (best match,
                                                                // popularity-weighted), rating, release, popularity
            @RequestParam(defaultValue = "false") boolean o, // order: true = ascending, false = descending
            @RequestParam(required = false) List<String> g, // genres: List of genres to filter by.
            @RequestParam(defaultValue = "false") boolean m, // maturity: Whether or not to filter out mature content.
            @RequestParam(defaultValue = "1") int p, // pages: How many pages there are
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
            case "rating" -> sortedResults = gameService.sortByRating(results, isAscending);
            case "release" -> sortedResults = gameService.sortByReleaseDate(results, isAscending);
            case "popularity" -> sortedResults = gameService.sortByPopularity(results, isAscending);
            default -> sortedResults = results;
        }

        List<Game> filteredResults;
        if (g != null && !g.isEmpty()) {
            filteredResults = gameService.filterByGenre(sortedResults, g);
        } else {
            filteredResults = sortedResults;
        }

        if (m) {
            filteredResults = gameService.removeMatureGames(filteredResults);
        }

        // genres come from the unfiltered list so the checklist doesn't shrink
        List<String> availableGenres = query.isEmpty() ? List.of()
                : gameService.getGenres(sortedResults).stream().sorted().toList();

        // add search query to suggestions
        if (p == 1 && results.size() > 0)
            searchSuggestionService.record(query, 1);

        model.addAttribute("type", "games");
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("query", query);
        model.addAttribute("availableGenres", availableGenres);
        model.addAttribute("selectedGenres", g == null ? List.of() : g);
        model.addAttribute("sort", s);
        model.addAttribute("ascending", o);
        model.addAttribute("hideMature", m);
        addPaging(model, filteredResults, p, 21);
        return "search";
    }

    @GetMapping("/search/users")
    public String searchUsers(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "relevance") String s, // sortingMethod: relevance, age
            @RequestParam(defaultValue = "false") boolean o, // ascending: false = newest -> oldest
            @RequestParam(defaultValue = "1") int p, // pages: How many pages there are
            Model model) {

        String query = q.trim();
        List<User> results = query.isEmpty() ? List.of() : userService.searchUsers(query);

        List<User> sortedResults;
        if (s.equals("age")) {
            sortedResults = userService.sortByID(results, o);
        } else {
            sortedResults = results;
        }

        model.addAttribute("type", "users");
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("query", query);
        model.addAttribute("sort", s);
        model.addAttribute("ascending", o);
        addPaging(model, sortedResults, p, 10);
        return "search";
    }

    @GetMapping("/search/playlists")
    public String searchPlaylists(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(defaultValue = "") String q, // search query
            @RequestParam(defaultValue = "relevance") String s, // sortingMethod: relevance, release, popularity
            @RequestParam(defaultValue = "false") boolean o, // ascending: false = newest / most liked first
            @RequestParam(defaultValue = "false") boolean m, // maturity: Whether or not to filter out mature content.
            @RequestParam(defaultValue = "1") int p, // pages: How many pages there are
            Model model) {

        String query = q.trim();
        List<PlaylistSummary> results = query.isEmpty() ? List.of() : playlistService.searchByTitle(query);

        final boolean isAscending = o;
        List<PlaylistSummary> sortedResults;
        switch (s.toLowerCase()) {
            case "release" -> sortedResults = playlistService.sortById(results, isAscending);
            case "popularity" -> sortedResults = playlistService.sortByLikes(results, isAscending);
            default -> sortedResults = results;
        }
        ;

        List<PlaylistSummary> filteredResults;
        if (m) {
            filteredResults = playlistService.removeMaturePlaylists(sortedResults);
        } else {
            filteredResults = sortedResults;
        }

        model.addAttribute("type", "playlists");
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("query", query);
        model.addAttribute("sort", s);
        model.addAttribute("ascending", o);
        model.addAttribute("hideMature", m);
        addPaging(model, filteredResults, p, 10);
        if (currentUser != null)
            model.addAttribute("notificationCount",
                    notificationService.getUserNotificationUnreadCount(currentUser.getId()));
        return "search";
    }

    private <T> void addPaging(Model model, List<T> all, int p, int pageSize) {
        int total = all.size();
        int totalPages = Math.max(1, (int) Math.ceil(total / (double) pageSize));
        int page = Math.min(Math.max(p, 1), totalPages); // clamp to a valid page

        int from = (page - 1) * pageSize;
        int to = Math.min(from + pageSize, total);

        model.addAttribute("results", all.subList(from, to));
        model.addAttribute("totalResults", total);
        model.addAttribute("page", page);
        model.addAttribute("totalPages", totalPages);
    }

    /** One autocomplete entry: enough to show a small cover and link to the game. */
    public record Suggestion(int id, String name, String year, String cover) {
    }

    @GetMapping("/search/suggestions")
    public ResponseEntity<List<Suggestion>> suggestions(@RequestParam("q") String q) {
        List<Suggestion> result = q.length() > MAX_RAW_LENGTH
                ? List.of()
                : gameService.getSuggestions(q).stream()
                        .map(g -> new Suggestion(g.getId(), g.getName(),
                                g.getReleaseDate() == null ? null : g.getReleaseDate().substring(0, 4),
                                g.getCoverLink()))
                        .toList();

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                .body(result);
    }
}
