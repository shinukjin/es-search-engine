package com.example.searchengine.admin;

import com.example.searchengine.config.SearchConfigService;
import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.IndexDefinitionService;
import com.example.searchengine.source.SourceConnector;
import com.example.searchengine.source.SourceRegistry;
import com.example.searchengine.sync.IncrementalSyncService;
import com.example.searchengine.sync.SyncStateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Index Definition", description = "검색 인덱스(도메인) 정의 관리")
@RestController
@RequestMapping("/api/admin/indexes")
@RequiredArgsConstructor
public class IndexDefinitionController {

    private final IndexDefinitionService definitionService;
    private final SearchConfigService searchConfigService;
    private final SourceRegistry sourceRegistry;
    private final IncrementalSyncService syncService;
    private final SyncStateService stateService;

    @Operation(summary = "인덱스 정의 목록")
    @GetMapping
    public List<IndexDefinition> list() {
        return definitionService.list();
    }

    @Operation(summary = "인덱스 정의 조회")
    @GetMapping("/{name}")
    public IndexDefinition get(@PathVariable String name) {
        return definitionService.get(name);
    }

    @Operation(summary = "사용 가능한 데이터 소스 종류")
    @GetMapping("/source-types")
    public List<String> sourceTypes() {
        return sourceRegistry.types();
    }

    @Operation(summary = "인덱스 정의 저장(생성/수정)",
            description = "저장 후 반영하려면 전체 색인이 필요합니다. 필드가 바뀌면 저장해 둔 mappings 덮어쓰기는 초기화됩니다.")
    @PutMapping("/{name}")
    public IndexDefinition save(@PathVariable String name, @RequestBody IndexDefinition body) {
        IndexDefinition input = new IndexDefinition(name, body.label(), body.esIndex(), body.sourceType(),
                body.sourceOptions(), body.fields(), body.defaultIndex());
        IndexDefinition saved = definitionService.save(input);
        searchConfigService.resetMappingsOverride(saved);
        return saved;
    }

    @Operation(summary = "인덱스 정의 삭제", description = "정의만 삭제합니다. ES 인덱스는 지우지 않습니다.")
    @DeleteMapping("/{name}")
    public void delete(@PathVariable String name) {
        definitionService.delete(name);
        stateService.delete(name);
    }

    @Operation(summary = "증분 동기화 실행",
            description = "마지막 기준값 이후 변경된 행만 반영합니다. 소스 옵션 updatedColumn이 필요하고, 먼저 전체 색인이 한 번 실행되어 있어야 합니다.")
    @PostMapping("/{name}/sync")
    public IncrementalSyncService.SyncResult sync(@PathVariable String name) {
        return syncService.run(definitionService.get(name));
    }

    @Operation(summary = "동기화 상태", description = "마지막 실행 시각/방식/결과와 기준값, 실행 중 여부.")
    @GetMapping("/{name}/sync-state")
    public SyncStateService.SyncStatus syncState(@PathVariable String name) {
        definitionService.get(name);
        return stateService.status(name);
    }

    @Operation(summary = "데이터 소스 연결 테스트",
            description = "본문의 정의(저장하지 않음)로 소스에 연결해 건수와 샘플 3건을 반환합니다.")
    @PostMapping("/test-source")
    public SourceConnector.SourceTestResult testSource(@RequestBody IndexDefinition body) {
        IndexDefinition def = new IndexDefinition(body.name() == null ? "test" : body.name(), body.label(), body.esIndex(),
                body.sourceType(), body.sourceOptions(), body.fields(), false);
        SourceConnector connector = sourceRegistry.get(def.sourceType());
        connector.validate(def);
        return connector.test(def);
    }
}
