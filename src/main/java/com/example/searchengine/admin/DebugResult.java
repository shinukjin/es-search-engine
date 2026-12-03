package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "검색 디버그 결과")
public record DebugResult(
        @Schema(description = "검색어") String query,
        @Schema(description = "전체 일치 건수") long total,
        @Schema(description = "검색 대상 필드와 가중치") List<String> fields,
        @Schema(description = "결과별 점수 분석") List<DebugHit> hits) {

    @Schema(description = "결과 하나의 점수 분석")
    public record DebugHit(
            @Schema(description = "상품 ID") String id,
            @Schema(description = "상품명") String name,
            @Schema(description = "브랜드") String brand,
            @Schema(description = "카테고리") String category,
            @Schema(description = "가격") Long price,
            @Schema(description = "총점") double score,
            @Schema(description = "필드별 점수") List<FieldScore> fieldScores,
            @Schema(description = "한글 요약") String summary,
            @Schema(description = "원본 계산 내역(Lucene explain)") ExplainNode explanation) {
    }

    @Schema(description = "필드별 점수")
    public record FieldScore(
            @Schema(description = "필드명") String field,
            @Schema(description = "가중치(boost)") double boost,
            @Schema(description = "가중치가 반영된 점수") double score,
            @Schema(description = "최종 점수를 결정한 필드 여부") boolean winner) {
    }

    @Schema(description = "원본 계산 내역 노드")
    public record ExplainNode(
            @Schema(description = "설명(영문 Lucene 표기)") String description,
            @Schema(description = "값") double value,
            @Schema(description = "하위 계산") List<ExplainNode> details) {
    }
}
