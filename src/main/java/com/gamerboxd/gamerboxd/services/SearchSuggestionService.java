package com.gamerboxd.gamerboxd.services;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.gamerboxd.gamerboxd.models.SearchSuggestion;
import com.gamerboxd.gamerboxd.repositories.SearchSuggestionRepository;
import com.gamerboxd.gamerboxd.utilities.SearchTermNormalizer;

@Service
public class SearchSuggestionService {
    private final SearchSuggestionRepository repository;

    public SearchSuggestionService(SearchSuggestionRepository repository) {
        this.repository = repository;
    }

    @Async("suggestionExecutor")
    public void record(String rawQuery, long amount) {
        SearchTermNormalizer.normalize(rawQuery).ifPresent(term -> {
            if (repository.incrementCount(term, amount) > 0) {
                return;
            }
            try {
                repository.save(new SearchSuggestion(0L, term, amount));
            } catch (DataIntegrityViolationException raced) {
                repository.incrementCount(term, amount);
            }
        });
    }
}
