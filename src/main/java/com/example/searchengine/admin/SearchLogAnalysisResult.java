package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "search_logs ES 집계 분석 결과")
public record SearchLogAnalysisResult(
        @Schema(description = "조회 기간(일)") int days,
        @Schema(description = "기간 내 검색 수") long total,
        @Schema(description = "결과 0건 검색 수") long zeroCount,
        @Schema(description = "0건 비율(0~1)") double zeroRate,
        @Schema(description = "일별 검색량") List<Bucket> daily,
        @Schema(description = "인기 검색어 상위") List<Bucket> topKeywords) {

    @Schema(description = "집계 구간")
    public record Bucket(
            @Schema(description = "구간 키") String key,
            @Schema(description = "건수") long count) {
    }
}
