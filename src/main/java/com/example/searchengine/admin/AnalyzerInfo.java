package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "분석 가능한 분석기 정보")
public record AnalyzerInfo(
        @Schema(description = "분석기 이름") String name,
        @Schema(description = "한글 설명") String description,
        @Schema(description = "예시 문장") String example) {
}
