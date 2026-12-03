package com.example.searchengine.search;

import com.example.searchengine.searchlog.PopularKeyword;
import com.example.searchengine.searchlog.SearchLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Search", description = "상품 검색, 자동완성, 인기 검색어")
@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;
    private final SearchLogService searchLogService;

    @Operation(summary = "상품 검색",
            description = "name(x3), brand(x2), description, category 필드를 multi_match로 검색합니다. 검색어는 검색 로그에 비동기로 저장됩니다.")
    @GetMapping
    public SearchResult search(
            @Parameter(description = "검색어", example = "무선 이어폰") @RequestParam @NotBlank String q,
            @Parameter(description = "결과 개수 (1~100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        SearchResult result = searchService.search(q.trim(), size);
        searchLogService.saveAsync(result.query(), result.total());
        return result;
    }

    @Operation(summary = "자동완성", description = "입력한 앞부분과 일치하는 상품명 후보를 반환합니다. (검색 로그에는 저장하지 않음)")
    @GetMapping("/autocomplete")
    public List<String> autocomplete(
            @Parameter(description = "입력 중인 검색어", example = "삼성 무") @RequestParam @NotBlank String q,
            @Parameter(description = "후보 개수 (1~20)", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(20) int size) {
        return searchService.autocomplete(q.trim(), size);
    }

    @Operation(summary = "인기 검색어", description = "최근 N일 동안 가장 많이 검색된 키워드를 검색 횟수 순으로 반환합니다.")
    @GetMapping("/popular")
    public List<PopularKeyword> popular(
            @Parameter(description = "집계 기간(일, 1~365)", example = "7")
            @RequestParam(defaultValue = "7") @Min(1) @Max(365) int days,
            @Parameter(description = "개수 (1~50)", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return searchLogService.popular(days, size);
    }
}
