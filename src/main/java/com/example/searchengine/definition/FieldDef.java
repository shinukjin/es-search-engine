package com.example.searchengine.definition;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "인덱스 필드 정의")
public record FieldDef(
        @Schema(description = "필드명 (영문/숫자/_)", example = "name") String name,
        @Schema(description = "text | keyword | long | integer | double | boolean | date", example = "text") String type,
        @Schema(description = "text 필드 분석기 (비우면 korean)", example = "korean") String analyzer,
        @Schema(description = "검색 가중치 기본값 (searchable일 때)", example = "3") Double boost,
        @Schema(description = "multi_match 검색 대상 여부") boolean searchable,
        @Schema(description = "자동완성(edge_ngram) 서브필드 생성 (text만)") boolean autocomplete,
        @Schema(description = "keyword 서브필드 생성 (text만, 집계/정렬용)") boolean keyword,
        @Schema(description = "화면 표시 역할: title | subtitle | body | price | image | tag | date | none", example = "title") String role) {

    public static final java.util.Set<String> TYPES =
            java.util.Set.of("text", "keyword", "long", "integer", "double", "boolean", "date");
    public static final java.util.Set<String> ROLES =
            java.util.Set.of("title", "subtitle", "body", "price", "image", "tag", "date", "none");

    public String roleOrNone() {
        return role == null || role.isBlank() ? "none" : role;
    }

    public double boostOrOne() {
        return boost == null ? 1.0 : boost;
    }
}
