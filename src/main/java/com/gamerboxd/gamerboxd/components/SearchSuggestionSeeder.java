package com.gamerboxd.gamerboxd.components;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.gamerboxd.gamerboxd.models.SearchSuggestion;
import com.gamerboxd.gamerboxd.repositories.SearchSuggestionRepository;
import com.gamerboxd.gamerboxd.services.IGDBService;
import com.gamerboxd.gamerboxd.utilities.SearchTermNormalizer;

@Component
public class SearchSuggestionSeeder implements ApplicationRunner {
    private final IGDBService igdbService;
    private final SearchSuggestionRepository searchSuggestionRepository;

    public SearchSuggestionSeeder(IGDBService igdbService, SearchSuggestionRepository searchSuggestionRepository) {
        this.igdbService = igdbService;
        this.searchSuggestionRepository = searchSuggestionRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long count = searchSuggestionRepository.countSearchSuggestions();
        // don't need to reseed if there are already suggestions seeded
        if (count > 25)
            return;

        List<String> titles = igdbService.get100MostPopularTitles();

        for (int i = 0; i < titles.size(); i++) {
            Optional<String> term = SearchTermNormalizer.normalize(titles.get(i));
            if (term.isEmpty())
                continue;

            SearchSuggestion suggestion = new SearchSuggestion(term.get(), 10);
            searchSuggestionRepository.save(suggestion);
        }
    }
}
