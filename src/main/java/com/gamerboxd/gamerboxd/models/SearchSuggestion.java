package com.gamerboxd.gamerboxd.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "search_suggestion", indexes = {
        @Index(name = "idx_search_suggestion_count", columnList = "search_count")
})
public class SearchSuggestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "term", nullable = false, unique = true, length = 100)
    private String term;

    @Column(name = "search_count", nullable = false)
    private long searchCount = 1;

    public SearchSuggestion(Long id, String term, long searchCount) {
        this.id = id;
        this.term = term;
        this.searchCount = searchCount;
    }

    public SearchSuggestion() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTerm() {
        return term;
    }

    public void setTerm(String term) {
        this.term = term;
    }

    public long getSearchCount() {
        return searchCount;
    }

    public void setSearchCount(long searchCount) {
        this.searchCount = searchCount;
    }
}
