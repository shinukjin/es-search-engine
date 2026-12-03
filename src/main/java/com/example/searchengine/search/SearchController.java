package com.example.searchengine.search;

import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.IndexDefinitionService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 검색 API. 정식 경로는 /api/indexes/{name}/...
 * 기존 /api/search/... 는 기본 인덱스를 대상으로 하는 호환 경로다.
 */
@Tag(name = "Search", description = "검색, 자동완성, 인기 검색어")
@RestController
@RequestMapping({"/api/indexes/{name}", "/api"})
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;
    private final SearchLogService searchLogService;
    private final IndexDefinitionService definitionService;

    @Operation(summary = "검색",
            description = "인덱스 정의의 검색 대상 필드를 검색 프로파일(가중치/연산자 등)로 multi_match 검색합니다. 검색어는 검색 로그에 비동기로 저장됩니다. "
                    + "경로에서 {name}을 생략한 /api/search 는 기본 인덱스를 사용합니다.")
    @GetMapping("/search")
    public SearchResult search(
            @PathVariable(required = false) String name,
            @Parameter(description = "검색어", example = "무선 이어폰") @RequestParam @NotBlank String q,
            @Parameter(description = "결과 개수 (1~100)", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "페이지 (1부터). 2페이지 이후와 필터 적용 검색은 검색 로그에 저장하지 않습니다.", example = "1")
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "필터: f.{필드명}=값 (여러 값은 반복, 같은 필드는 OR, 다른 필드는 AND). 사용 가능한 필드는 응답의 facets 참고", hidden = true)
            @RequestParam org.springframework.util.MultiValueMap<String, String> params) {
        java.util.Map<String, List<String>> filters = new java.util.LinkedHashMap<>();
        params.forEach((k, v) -> {
            if (k.startsWith("f.") && k.length() > 2) {
                filters.put(k.substring(2), v);
            }
        });
        IndexDefinition def = definitionService.resolve(name);
        SearchResult result = searchService.search(def, q.trim(), page, size, filters);
        if (page == 1 && filters.isEmpty()) {
            searchLogService.saveAsync(def.name(), result.query(), result.total());
        }
        return result;
    }

    @Operation(summary = "자동완성", description = "입력한 앞부분과 일치하는 title 후보를 반환합니다. (검색 로그에는 저장하지 않음)")
    @GetMapping("/search/autocomplete")
    public List<String> autocomplete(
            @PathVariable(required = false) String name,
            @Parameter(description = "입력 중인 검색어", example = "삼성 무") @RequestParam @NotBlank String q,
            @Parameter(description = "후보 개수 (1~20)", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(20) int size) {
        return searchService.autocomplete(definitionService.resolve(name), q.trim(), size);
    }

    @Operation(summary = "인기 검색어", description = "최근 N일 동안 해당 인덱스에서 가장 많이 검색된 키워드를 검색 횟수 순으로 반환합니다.")
    @GetMapping("/search/popular")
    public List<PopularKeyword> popular(
            @PathVariable(required = false) String name,
            @Parameter(description = "집계 기간(일, 1~365)", example = "7")
            @RequestParam(defaultValue = "7") @Min(1) @Max(365) int days,
            @Parameter(description = "개수 (1~50)", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return searchLogService.popular(definitionService.resolve(name).name(), days, size);
    }
}
