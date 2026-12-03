package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "인덱스 통계 (ES 집계 결과)")
public record StatsResult(
        @Schema(description = "전체 문서 수") long total,
        @Schema(description = "tag 역할 필드별 문서 수") List<Bucket> categories,
        @Schema(description = "subtitle 역할 필드별 문서 수 (상위 10)") List<Bucket> brands,
        @Schema(description = "price 역할 숫자 필드의 구간별 문서 수 (구간 시작값)") List<Bucket> prices,
        @Schema(description = "tag 필드명 (없으면 null)") String tagField,
        @Schema(description = "subtitle 필드명 (없으면 null)") String subtitleField,
        @Schema(description = "price 필드명 (없으면 null)") String priceField,
        @Schema(description = "가격 구간 크기") double priceInterval) {

    @Schema(description = "집계 구간")
    public record Bucket(
            @Schema(description = "구간 이름") String key,
            @Schema(description = "문서 수") long count) {
    }
}
