package com.gamerboxd.gamerboxd.repositories;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gamerboxd.gamerboxd.models.SearchSuggestion;

import jakarta.transaction.Transactional;

public interface SearchSuggestionRepository extends JpaRepository<SearchSuggestion, Long> {
        @Query("""
                        select s.term
                        from SearchSuggestion s
                        where s.term like :pattern escape '\\'
                          and s.searchCount >= :minCount
                        order by s.searchCount desc, s.term asc
                        """)

        List<String> findSuggestions(@Param("pattern") String pattern,
                        @Param("minCount") long minCount,
                        Pageable pageable);

        @Transactional
        @Modifying(clearAutomatically = true)
        @Query("""
                        update SearchSuggestion s
                        set s.searchCount = s.searchCount + :amount
                        where s.term = :term
                        """)
        int incrementCount(@Param("term") String term,
                        @Param("amount") long amount);

        @Query("select count(s) from SearchSuggestion s")
        long countSearchSuggestions();

}
