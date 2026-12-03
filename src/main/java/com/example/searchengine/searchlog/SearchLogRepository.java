package com.example.searchengine.searchlog;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SearchLogRepository extends JpaRepository<SearchLog, Long> {

    @Query("""
            select new com.example.searchengine.searchlog.PopularKeyword(s.keyword, count(s))
            from SearchLog s
            where s.searchedAt >= :from and coalesce(s.indexName, 'products') = :index
            group by s.keyword
            order by count(s) desc, s.keyword asc
            """)
    List<PopularKeyword> findPopular(@Param("index") String index, @Param("from") LocalDateTime from, Pageable pageable);

    /** 결과가 0건이었던 검색어를 횟수순으로 집계한다. */
    @Query("""
            select new com.example.searchengine.searchlog.PopularKeyword(s.keyword, count(s))
            from SearchLog s
            where s.searchedAt >= :from and s.resultCount = 0 and coalesce(s.indexName, 'products') = :index
            group by s.keyword
            order by count(s) desc, s.keyword asc
            """)
    List<PopularKeyword> findZeroResult(@Param("index") String index, @Param("from") LocalDateTime from, Pageable pageable);

    @Query("select s from SearchLog s where coalesce(s.indexName, 'products') = :index order by s.searchedAt desc")
    List<SearchLog> findRecent(@Param("index") String index, Pageable pageable);
}
