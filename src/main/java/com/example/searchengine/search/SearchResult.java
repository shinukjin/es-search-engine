package com.example.searchengine.search;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "검색 결과")
public record SearchResult(
        @Schema(description = "검색어") String query,
        @Schema(description = "전체 일치 건수") long total,
        @Schema(description = "서버 처리 시간(ms)") long tookMs,
        @Schema(description = "검색된 상품 목록") List<ProductDocument> items) {
}
