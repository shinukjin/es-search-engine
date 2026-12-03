package com.example.searchengine.index;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "색인 결과")
public record IndexResult(
        @Schema(description = "색인된 문서 수") long indexed,
        @Schema(description = "소요 시간(ms)") long tookMs) {
}
