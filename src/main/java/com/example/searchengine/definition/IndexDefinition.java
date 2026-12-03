package com.example.searchengine.definition;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Schema(description = "검색 인덱스 정의 (도메인 하나)")
public record IndexDefinition(
        @Schema(description = "논리 이름. API 경로에 쓰인다 (영문 소문자/숫자/_/-)", example = "products") String name,
        @Schema(description = "화면 표시 이름", example = "상품") String label,
        @Schema(description = "Elasticsearch 인덱스 이름", example = "products") String esIndex,
        @Schema(description = "데이터 소스 종류 (예: product-jpa, demo-articles)", example = "product-jpa") String sourceType,
        @Schema(description = "데이터 소스 옵션 (소스 종류별)") Map<String, String> sourceOptions,
        @Schema(description = "필드 목록") List<FieldDef> fields,
        @Schema(description = "기본 인덱스 여부 (기존 /api/search가 사용)") boolean defaultIndex) {

    /** role에 해당하는 첫 필드. */
    public Optional<FieldDef> fieldByRole(String role) {
        return fields.stream().filter(f -> role.equals(f.roleOrNone())).findFirst();
    }

    public Optional<FieldDef> field(String name) {
        return fields.stream().filter(f -> f.name().equals(name)).findFirst();
    }

    /** 자동완성 서브필드를 가진 필드 (title 역할 우선). */
    public Optional<FieldDef> autocompleteField() {
        return fields.stream().filter(f -> f.autocomplete() && "title".equals(f.roleOrNone())).findFirst()
                .or(() -> fields.stream().filter(FieldDef::autocomplete).findFirst());
    }

    /** 역할 → 필드명 (화면 렌더링용). */
    public Map<String, String> roleMap() {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        for (FieldDef f : fields) {
            String r = f.roleOrNone();
            if (!"none".equals(r)) {
                m.putIfAbsent(r, f.name());
            }
        }
        return m;
    }
}
