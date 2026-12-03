package com.example.searchengine.search;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

@Schema(description = "검색 결과")
public record SearchResult(
        @Schema(description = "인덱스 논리 이름") String index,
        @Schema(description = "검색어") String query,
        @Schema(description = "전체 일치 건수") long total,
        @Schema(description = "서버 처리 시간(ms)") long tookMs,
        @Schema(description = "현재 페이지 (1부터)") int page,
        @Schema(description = "페이지 크기") int size,
        @Schema(description = "화면 역할 → 필드명 (title, subtitle, body, price, image, tag, date)") Map<String, String> roles,
        @Schema(description = "검색된 문서 목록 (필드는 인덱스 정의에 따름, id 포함)") List<Map<String, Object>> items,
        @Schema(description = "필터용 집계 (tag/subtitle 역할의 keyword 필드). 선택한 필터가 적용된 결과 기준") List<Facet> facets) {

    @Schema(description = "필드별 값 집계")
    public record Facet(String field, List<Bucket> buckets) {
    }

    public record Bucket(String value, long count) {
    }
}
