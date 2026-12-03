package com.example.searchengine.searchlog;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "인기 검색어")
public record PopularKeyword(
        @Schema(description = "검색어(소문자 정규화)") String keyword,
        @Schema(description = "검색 횟수") long count) {
}
