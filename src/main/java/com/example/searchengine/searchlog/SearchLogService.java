package com.example.searchengine.searchlog;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchLogService {

    private static final int MAX_KEYWORD_LENGTH = 200;

    private final SearchLogRepository searchLogRepository;
    private final ElasticsearchOperations elasticsearchOperations;
    private final SearchLogIndexService searchLogIndexService;

    /** 검색 응답을 지연시키지 않도록 비동기로 저장한다. MSSQL + ES 이중 적재. 실패해도 검색에는 영향 없음. */
    @Async
    public void saveAsync(String indexName, String keyword, long resultCount) {
        String normalized = normalize(keyword);
        try {
            searchLogRepository.save(new SearchLog(indexName, normalized, resultCount));
        } catch (Exception e) {
            log.warn("검색 로그 MSSQL 저장 실패: {}", e.getMessage());
        }
        try {
            searchLogIndexService.ensureIndex();
            elasticsearchOperations.save(SearchLogDocument.builder()
                    .id(UUID.randomUUID().toString())
                    .indexName(indexName)
                    .keyword(normalized)
                    .resultCount(resultCount)
                    .searchedAt(Instant.now())
                    .zeroResult(resultCount == 0)
                    .build());
        } catch (Exception e) {
            log.warn("검색 로그 ES 저장 실패: {}", e.getMessage());
        }
    }

    static String normalize(String keyword) {
        String normalized = keyword.trim().toLowerCase();
        if (normalized.length() > MAX_KEYWORD_LENGTH) {
            return normalized.substring(0, MAX_KEYWORD_LENGTH);
        }
        return normalized;
    }

    public List<SearchLogItem> recent(String indexName, int size) {
        return searchLogRepository.findRecent(indexName, PageRequest.of(0, size)).stream()
                .map(l -> new SearchLogItem(l.getKeyword(), l.getResultCount(), l.getSearchedAt()))
                .toList();
    }

    public List<PopularKeyword> zeroResult(String indexName, int days, int size) {
        return searchLogRepository.findZeroResult(indexName, LocalDateTime.now().minusDays(days), PageRequest.of(0, size));
    }

    public List<PopularKeyword> popular(String indexName, int days, int size) {
        LocalDateTime from = LocalDateTime.now().minusDays(days);
        return searchLogRepository.findPopular(indexName, from, PageRequest.of(0, size));
    }
}
