package com.example.searchengine.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "분석기 테스트 결과")
public record AnalyzeResult(
        @Schema(description = "사용한 분석기") String analyzer,
        @Schema(description = "입력 문장") String text,
        @Schema(description = "분석된 단어 목록") List<TokenInfo> tokens) {

    @Schema(description = "분석된 단어 하나")
    public record TokenInfo(
            @Schema(description = "단어(역색인에 저장되는 값)") String token,
            @Schema(description = "순서") int position,
            @Schema(description = "원문 시작 위치") int startOffset,
            @Schema(description = "원문 끝 위치") int endOffset,
            @Schema(description = "토큰 타입") String type) {
    }
}
