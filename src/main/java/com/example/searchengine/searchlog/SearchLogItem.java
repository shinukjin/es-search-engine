package com.example.searchengine.searchlog;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "검색 로그 한 건")
public record SearchLogItem(
        @Schema(description = "검색어(소문자 정규화)") String keyword,
        @Schema(description = "결과 건수") long resultCount,
        @Schema(description = "검색 시각") LocalDateTime searchedAt) {
}
