package com.example.searchengine.config;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "색인 프로파일 (재색인 후 반영)")
public record IndexConfigView(
        @Schema(description = "settings JSON") String settingsJson,
        @Schema(description = "mappings JSON") String mappingsJson,
        @Schema(description = "nori decompound_mode") String noriDecompoundMode,
        @Schema(description = "edge_ngram min_gram") int minGram,
        @Schema(description = "edge_ngram max_gram") int maxGram,
        @Schema(description = "number_of_shards") int shards,
        @Schema(description = "number_of_replicas") int replicas) {
}
