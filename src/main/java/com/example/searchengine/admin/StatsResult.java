package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "상품 통계 (ES 집계 결과)")
public record StatsResult(
        @Schema(description = "전체 문서 수") long total,
        @Schema(description = "카테고리별 상품 수") List<Bucket> categories,
        @Schema(description = "브랜드별 상품 수 (상위 10)") List<Bucket> brands,
        @Schema(description = "가격대별 상품 수 (5만원 단위, 구간 시작가)") List<Bucket> prices) {

    @Schema(description = "집계 구간")
    public record Bucket(
            @Schema(description = "구간 이름") String key,
            @Schema(description = "문서 수") long count) {
    }
}
