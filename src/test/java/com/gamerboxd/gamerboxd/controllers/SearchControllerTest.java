package com.gamerboxd.gamerboxd.controllers;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.services.GameService;
import com.gamerboxd.gamerboxd.services.NotificationService;
import com.gamerboxd.gamerboxd.services.UserService;
import com.gamerboxd.gamerboxd.services.PlaylistService;
import com.gamerboxd.gamerboxd.services.SearchSuggestionService;

class SearchControllerTest {
    private GameService gameService;
    private NotificationService notificationService;
    private UserService userService;
    private PlaylistService playlistService;
    private MockMvc mockMvc;
    private SearchSuggestionService searchSuggestionService;

    @BeforeEach
    void setUp() {
        gameService = mock(GameService.class);
        notificationService = mock(NotificationService.class);
        userService = mock(UserService.class);
        playlistService = mock(PlaylistService.class);
        searchSuggestionService = mock(SearchSuggestionService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SearchController(gameService, notificationService, userService, playlistService,
                        searchSuggestionService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                // the "search" view shares its name with the /search URL, which the default
                // resolver rejects
                .setViewResolvers(new InternalResourceViewResolver("/templates/", ".html"))
                .build();
    }

    @Test
    void search_trimsQueryAndShowsResults() throws Exception {
        List<Game> results = List.of(mock(Game.class));
        when(gameService.getSearchResultsByName("portal", 500)).thenReturn(results);

        mockMvc.perform(get("/search/games").param("q", "  portal "))
                .andExpect(status().isOk())
                .andExpect(view().name("search"))
                .andExpect(model().attribute("query", "portal"))
                .andExpect(model().attribute("results", results));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   " })
    void search_blankQuery_skipsLookup(String q) throws Exception {
        mockMvc.perform(get("/search/games").param("q", q))
                .andExpect(status().isOk())
                .andExpect(model().attribute("query", ""))
                .andExpect(model().attribute("results", List.of()));

        verifyNoInteractions(gameService);
    }

    @Test
    void search_missingQuery_skipsLookup() throws Exception {
        mockMvc.perform(get("/search/games"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("results", List.of()));

        verifyNoInteractions(gameService);
    }

    @Test
    void suggestions_returnsServiceResults() throws Exception {
        Game halo = new Game(740, "Halo: Combat Evolved", null, "2001-11-15", null, 0, null, List.of(), List.of(),
                List.of(), "cover.webp", List.of());
        when(gameService.getSuggestions("halo")).thenReturn(List.of(halo));

        mockMvc.perform(get("/search/suggestions").param("q", "halo"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        "[{\"id\":740,\"name\":\"Halo: Combat Evolved\",\"year\":\"2001\",\"cover\":\"cover.webp\"}]"));
    }

    @Test
    void suggestions_emptyQuery_returnsServiceResults() throws Exception {
        when(gameService.getSuggestions("")).thenReturn(List.of());

        mockMvc.perform(get("/search/suggestions").param("q", ""))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void suggestions_tooLongQuery_returnsEmptyWithoutCallingService() throws Exception {
        String tooLong = "a".repeat(201);

        mockMvc.perform(get("/search/suggestions").param("q", tooLong))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(gameService, never()).getSuggestions(anyString());
    }
}
