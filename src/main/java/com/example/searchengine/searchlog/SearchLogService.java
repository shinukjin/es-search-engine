package com.example.searchengine.searchlog;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchLogService {

    private static final int MAX_KEYWORD_LENGTH = 200;

    private final SearchLogRepository searchLogRepository;

    /** 검색 응답을 지연시키지 않도록 비동기로 저장한다. 실패해도 검색에는 영향을 주지 않는다. */
    @Async
    public void saveAsync(String keyword, long resultCount) {
        try {
            String normalized = keyword.trim().toLowerCase();
            if (normalized.length() > MAX_KEYWORD_LENGTH) {
                normalized = normalized.substring(0, MAX_KEYWORD_LENGTH);
            }
            searchLogRepository.save(new SearchLog(normalized, resultCount));
        } catch (Exception e) {
            log.warn("검색 로그 저장 실패: {}", e.getMessage());
        }
    }

    public List<SearchLogItem> recent(int size) {
        return searchLogRepository.findAllByOrderBySearchedAtDesc(PageRequest.of(0, size)).stream()
                .map(l -> new SearchLogItem(l.getKeyword(), l.getResultCount(), l.getSearchedAt()))
                .toList();
    }

    public List<PopularKeyword> zeroResult(int days, int size) {
        return searchLogRepository.findZeroResult(LocalDateTime.now().minusDays(days), PageRequest.of(0, size));
    }

    public List<PopularKeyword> popular(int days, int size) {
        LocalDateTime from = LocalDateTime.now().minusDays(days);
        return searchLogRepository.findPopular(from, PageRequest.of(0, size));
    }
}
