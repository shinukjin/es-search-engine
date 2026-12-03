package com.example.searchengine.config;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.LinkedHashMap;
import java.util.Map;

@Schema(description = "검색 프로파일 (즉시 반영)")
public record SearchProfile(
        @Schema(description = "필드별 가중치 (0이면 검색 제외)") Map<String, Double> boosts,
        @Schema(description = "or | and", example = "or") String operator,
        @Schema(description = "best_fields | most_fields | cross_fields", example = "best_fields") String multiMatchType,
        @Schema(description = "minimum_should_match (빈 문자열이면 미사용)", example = "") String minimumShouldMatch,
        @Schema(description = "off | AUTO | 1 | 2", example = "off") String fuzziness,
        @Schema(description = "기본 검색 size 제안 (1~50)", example = "20") int defaultSize) {

    public static SearchProfile defaults() {
        Map<String, Double> boosts = new LinkedHashMap<>();
        boosts.put("name", 3.0);
        boosts.put("brand", 2.0);
        boosts.put("description", 1.0);
        boosts.put("category", 1.0);
        return new SearchProfile(boosts, "or", "best_fields", "", "off", 20);
    }

    public SearchProfile normalized() {
        Map<String, Double> b = new LinkedHashMap<>();
        Map<String, Double> src = boosts == null ? Map.of() : boosts;
        for (String f : new String[] {"name", "brand", "description", "category"}) {
            double v = src.getOrDefault(f, 0.0);
            if (v < 0) {
                v = 0;
            }
            b.put(f, v);
        }
        String op = "and".equalsIgnoreCase(operator) ? "and" : "or";
        String type = switch (multiMatchType == null ? "" : multiMatchType) {
            case "most_fields", "cross_fields" -> multiMatchType;
            default -> "best_fields";
        };
        String msm = minimumShouldMatch == null ? "" : minimumShouldMatch.trim();
        String fuzz = switch (fuzziness == null ? "off" : fuzziness) {
            case "AUTO", "1", "2" -> fuzziness;
            default -> "off";
        };
        int size = defaultSize < 1 ? 20 : Math.min(defaultSize, 50);
        return new SearchProfile(b, op, type, msm, fuzz, size);
    }
}
