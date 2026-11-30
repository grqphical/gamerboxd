package com.gamerboxd.gamerboxd.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import com.gamerboxd.gamerboxd.models.SearchSuggestion;
import com.gamerboxd.gamerboxd.repositories.SearchSuggestionRepository;

@ExtendWith(MockitoExtension.class)
class SearchSuggestionServiceTest {

    @Mock
    private SearchSuggestionRepository repository;

    @InjectMocks
    private SearchSuggestionService service;

    @Test
    void record_nullQuery_doesNotTouchRepository() {
        service.record(null, 1);

        verify(repository, never()).incrementCount(anyString(), anyLong());
        verify(repository, never()).save(any());
    }

    @Test
    void record_tooShortQuery_doesNotTouchRepository() {
        service.record("a", 1);

        verify(repository, never()).incrementCount(anyString(), anyLong());
        verify(repository, never()).save(any());
    }

    @Test
    void record_existingTerm_incrementsCountAndSkipsSave() {
        when(repository.incrementCount("halo", 1L)).thenReturn(1);

        service.record("halo", 1);

        verify(repository).incrementCount("halo", 1L);
        verify(repository, never()).save(any());
    }

    @Test
    void record_newTerm_incrementsThenSaves() {
        when(repository.incrementCount("halo", 1L)).thenReturn(0);

        service.record("halo", 1);

        verify(repository).incrementCount("halo", 1L);
        verify(repository).save(argThat(s ->
                "halo".equals(s.getTerm()) && s.getSearchCount() == 1L));
    }

    @Test
    void record_raceOnSave_incrementsCountAgain() {
        when(repository.incrementCount("halo", 1L)).thenReturn(0);
        when(repository.save(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        service.record("halo", 1);

        verify(repository, times(2)).incrementCount("halo", 1L);
        verify(repository).save(argThat(s ->
                "halo".equals(s.getTerm()) && s.getSearchCount() == 1L));
    }

    @Test
    void getSuggestions_nullQuery_returnsEmpty() {
        assertTrue(service.getSuggestions(null).isEmpty());
    }

    @Test
    void getSuggestions_tooShortQuery_returnsEmpty() {
        assertTrue(service.getSuggestions("a").isEmpty());
    }

    @Test
    void getSuggestions_matchingSuggestions_returnsLimitedList() {
        when(repository.findSuggestions("halo%", 3L, PageRequest.of(0, 8)))
                .thenReturn(List.of("halo", "halo 2", "halo 3"));

        List<String> result = service.getSuggestions("halo");

        assertEquals(List.of("halo", "halo 2", "halo 3"), result);
        verify(repository).findSuggestions("halo%", 3L, PageRequest.of(0, 8));
    }

    @Test
    void getSuggestions_noMatches_returnsEmpty() {
        when(repository.findSuggestions("xyz%", 3L, PageRequest.of(0, 8))).thenReturn(List.of());

        assertTrue(service.getSuggestions("xyz").isEmpty());
    }
}
