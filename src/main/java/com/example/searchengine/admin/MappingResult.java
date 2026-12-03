package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "인덱스 매핑/설정 조회 결과")
public record MappingResult(
        @Schema(description = "인덱스 이름") String index,
        @Schema(description = "ES 원본 매핑 JSON 문자열") String mappingJson,
        @Schema(description = "ES 원본 설정 JSON 문자열") String settingsJson) {
}
