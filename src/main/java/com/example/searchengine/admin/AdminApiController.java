package com.example.searchengine.admin;

import com.example.searchengine.config.IndexConfigView;
import com.example.searchengine.config.SearchConfigService;
import com.example.searchengine.config.SearchProfile;
import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.IndexDefinitionService;
import com.example.searchengine.searchlog.PopularKeyword;
import com.example.searchengine.searchlog.SearchLogItem;
import com.example.searchengine.searchlog.SearchLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리 화면용 읽기 전용 API. 인증이 없으므로 개발 환경 전용이다. */
@Tag(name = "Admin", description = "관리 화면용 읽기 전용 API")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminApiController {

    private final AdminEsService adminEsService;
    private final SearchLogService searchLogService;
    private final SearchConfigService searchConfigService;
    private final IndexDefinitionService definitionService;

    @Operation(summary = "대시보드 현황", description = "ES 클러스터/인덱스 상태와 원본 데이터-ES 건수 비교를 반환합니다.")
    @GetMapping("/dashboard")
    public DashboardResponse dashboard(@Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index) {
        return adminEsService.dashboard(definitionService.resolve(index));
    }

    @Operation(summary = "분석기 목록", description = "분석기 테스트에서 선택할 수 있는 분석기와 한글 설명을 반환합니다.")
    @GetMapping("/analyzers")
    public List<AnalyzerInfo> analyzers() {
        return adminEsService.analyzers();
    }

    @Operation(summary = "인덱스 매핑/설정", description = "products 인덱스의 실제 매핑과 설정 원본(JSON 문자열)을 반환합니다.")
    @GetMapping("/mapping")
    public MappingResult mapping(@Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index) {
        return adminEsService.mapping(definitionService.resolve(index));
    }

    @Operation(summary = "검색 프로파일 조회", description = "필드 중요도·연산자·fuzziness 등 (즉시 반영되는 값).")
    @GetMapping("/config/search")
    public SearchProfile getSearchConfig(@Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index) {
        return searchConfigService.getSearchProfile(definitionService.resolve(index));
    }

    @Operation(summary = "검색 프로파일 저장", description = "저장 즉시 검색/디버그에 반영됩니다. 재색인 불필요.")
    @PutMapping("/config/search")
    public SearchProfile saveSearchConfig(@Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index, @RequestBody SearchProfile profile) {
        return searchConfigService.saveSearchProfile(definitionService.resolve(index), profile);
    }

    @Operation(summary = "색인 프로파일 조회", description = "settings/mappings JSON과 nori·ngram·샤드 요약.")
    @GetMapping("/config/index")
    public IndexConfigView getIndexConfig(@Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index) {
        return searchConfigService.getIndexConfig(definitionService.resolve(index));
    }

    @Operation(summary = "색인 프로파일 저장",
            description = "applyForm=true면 폼 값(nori/ngram/샤드)을 settings에 합친 뒤 저장. 반영하려면 전체 재색인 필요.")
    @PutMapping("/config/index")
    public IndexConfigView saveIndexConfig(
            @Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index,
            @RequestBody IndexConfigView view,
            @Parameter(description = "true: 폼 옵션을 settings에 merge / false: JSON 그대로")
            @RequestParam(defaultValue = "true") boolean applyForm) {
        return searchConfigService.saveIndexConfig(definitionService.resolve(index), view, applyForm);
    }

    @Operation(summary = "인덱스 통계", description = "tag/subtitle 역할 필드별 문서 수와 price 역할 필드의 구간 분포를 ES 집계로 반환합니다.")
    @GetMapping("/stats")
    public StatsResult stats(@Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index) {
        return adminEsService.stats(definitionService.resolve(index));
    }

    @Operation(summary = "최근 검색 로그", description = "최근 검색 기록을 최신순으로 반환합니다.")
    @GetMapping("/logs/recent")
    public List<SearchLogItem> recentLogs(
            @Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index,
            @Parameter(description = "개수 (1~200)", example = "50") @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return searchLogService.recent(definitionService.resolve(index).name(), size);
    }

    @Operation(summary = "결과 없는 검색어", description = "결과가 0건이었던 검색어를 기간 내 횟수순으로 반환합니다.")
    @GetMapping("/logs/zero-result")
    public List<PopularKeyword> zeroResultLogs(
            @Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index,
            @Parameter(description = "기간(일, 1~90)", example = "7") @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return searchLogService.zeroResult(definitionService.resolve(index).name(), days, 50);
    }

    @Operation(summary = "기간별 인기 검색어", description = "지정 기간 내 인기 검색어 상위 20개를 반환합니다.")
    @GetMapping("/logs/popular")
    public List<PopularKeyword> popularLogs(
            @Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index,
            @Parameter(description = "기간(일, 1~90)", example = "7") @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return searchLogService.popular(definitionService.resolve(index).name(), days, 20);
    }

    @Operation(summary = "검색 로그 ES 분석", description = "search_logs 인덱스의 일별 검색량, 인기 검색어, 0건 비율을 반환합니다.")
    @GetMapping("/logs/analysis")
    public SearchLogAnalysisResult logAnalysis(
            @Parameter(description = "기간(일, 1~90)", example = "7") @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return adminEsService.searchLogAnalysis(days);
    }

    @Operation(summary = "검색 디버그",
            description = "검색 API와 같은 쿼리를 explain=true로 실행해 결과별 총점과 필드별 점수, 원본 계산 내역을 반환합니다.")
    @GetMapping("/debug")
    public DebugResult debug(
            @Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index,
            @Parameter(description = "검색어", example = "무선 이어폰") @RequestParam @NotBlank @Size(max = 100) String q,
            @Parameter(description = "분석할 결과 개수 (1~20)", example = "5")
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) int size) {
        return adminEsService.debug(definitionService.resolve(index), q.trim(), size);
    }

    @Operation(summary = "분석기 테스트", description = "문장을 선택한 분석기로 분석해 단어(token) 목록을 반환합니다.")
    @GetMapping("/analyze")
    public AnalyzeResult analyze(
            @Parameter(description = "인덱스 논리 이름 (생략 시 기본 인덱스)", example = "products") @RequestParam(required = false) String index,
            @Parameter(description = "분석기 이름", example = "korean") @RequestParam @NotBlank String analyzer,
            @Parameter(description = "분석할 문장 (최대 300자)", example = "삼성 무선이어폰")
            @RequestParam @NotBlank @Size(max = 300) String text) {
        return adminEsService.analyze(definitionService.resolve(index), analyzer, text);
    }
}
