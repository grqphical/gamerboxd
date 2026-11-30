package com.gamerboxd.gamerboxd.services;

import java.util.List;
import java.util.Optional;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.gamerboxd.gamerboxd.models.SearchSuggestion;
import com.gamerboxd.gamerboxd.repositories.SearchSuggestionRepository;
import com.gamerboxd.gamerboxd.utilities.SearchTermNormalizer;

@Service
public class SearchSuggestionService {
    private static final int LIMIT = 8;
    // A term must have been searched at least this many times to be shown.
    private static final long MIN_COUNT = 3;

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

    @Cacheable(cacheNames = "suggestions", key = "T(com.gamerboxd.gamerboxd.utilities.SearchTermNormalizer).normalize(#rawQuery).orElse('')")

    public List<String> getSuggestions(String rawQuery) {
        Optional<String> term = SearchTermNormalizer.normalize(rawQuery);
        if (term.isEmpty()) {
            return List.of();
        }
        String pattern = SearchTermNormalizer.escapeLike(term.get()) + "%";
        return repository.findSuggestions(pattern, MIN_COUNT, PageRequest.of(0, LIMIT));
    }
}
