package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리 대시보드 현황")
public record DashboardResponse(
        @Schema(description = "ES 연결 여부") boolean esAvailable,
        @Schema(description = "ES 버전") String esVersion,
        @Schema(description = "클러스터 상태 코드(green/yellow/red)") String clusterStatus,
        @Schema(description = "클러스터 상태 한글 표시") String clusterStatusLabel,
        @Schema(description = "products 인덱스 존재 여부") boolean indexExists,
        @Schema(description = "products ES 문서 수") Long esDocCount,
        @Schema(description = "인덱스 저장 용량(byte)") Long storeBytes,
        @Schema(description = "주 샤드 수") Integer primaryShards,
        @Schema(description = "Nori 플러그인 설치 여부") boolean noriInstalled,
        @Schema(description = "MSSQL 상품 수") long dbCount,
        @Schema(description = "동기화 상태(IN_SYNC/OUT_OF_SYNC/NOT_INDEXED/UNKNOWN)") String syncStatus,
        @Schema(description = "동기화 상태 한글 설명") String syncMessage,
        @Schema(description = "search_logs 인덱스 존재 여부") boolean searchLogsExists,
        @Schema(description = "search_logs 문서 수") Long searchLogsCount) {
}
