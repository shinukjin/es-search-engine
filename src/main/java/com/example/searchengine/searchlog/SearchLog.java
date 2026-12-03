package com.example.searchengine.searchlog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "search_log", indexes = @Index(name = "ix_search_log_searched_at", columnList = "searchedAt"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SearchLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 검색한 인덱스(논리 이름). 다중 인덱스 도입 전 기록은 null이며 products로 취급한다. */
    @Column(length = 100)
    private String indexName;

    @Column(nullable = false, length = 200)
    private String keyword;

    @Column(nullable = false)
    private long resultCount;

    @Column(nullable = false)
    private LocalDateTime searchedAt;

    public SearchLog(String indexName, String keyword, long resultCount) {
        this.indexName = indexName;
        this.keyword = keyword;
        this.resultCount = resultCount;
        this.searchedAt = LocalDateTime.now();
    }
}
