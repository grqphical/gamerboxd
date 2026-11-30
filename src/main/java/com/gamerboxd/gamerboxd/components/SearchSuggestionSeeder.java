package com.gamerboxd.gamerboxd.components;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.gamerboxd.gamerboxd.models.SearchSuggestion;
import com.gamerboxd.gamerboxd.repositories.SearchSuggestionRepository;
import com.gamerboxd.gamerboxd.services.IGDBService;
import com.gamerboxd.gamerboxd.utilities.SearchTermNormalizer;

@Component
@Profile("!test")
public class SearchSuggestionSeeder implements ApplicationRunner {
    private final IGDBService igdbService;
    private final SearchSuggestionRepository searchSuggestionRepository;

    private static final Logger log = LoggerFactory.getLogger(SearchSuggestionSeeder.class);

    public SearchSuggestionSeeder(IGDBService igdbService, SearchSuggestionRepository searchSuggestionRepository) {
        this.igdbService = igdbService;
        this.searchSuggestionRepository = searchSuggestionRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long count = searchSuggestionRepository.countSearchSuggestions();
        // don't need to reseed if there are already suggestions seeded
        if (count > 200) {
            log.info("Skipping database seeding");
            return;
        }
        log.info("Seeding database. This may take a few minutes...");

        List<String> titles = igdbService.get250MostPopularTitles();

        for (int i = 0; i < titles.size(); i++) {
            Optional<String> term = SearchTermNormalizer.normalize(titles.get(i));
            if (term.isEmpty())
                continue;

            SearchSuggestion suggestion = new SearchSuggestion(term.get(), 10);

            try {
                searchSuggestionRepository.save(suggestion);
            } catch (DataIntegrityViolationException e) {
                // already in the database (e.g. from a previous partial run); skip it
                log.debug("Skipping existing suggestion '{}'", term.get());
            }
        }
        log.info("Database seeding complete, app is now ready");
    }
}
