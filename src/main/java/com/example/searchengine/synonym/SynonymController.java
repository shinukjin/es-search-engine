package com.example.searchengine.synonym;

import com.example.searchengine.definition.IndexDefinitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Synonym", description = "검색 시점 동의어 사전")
@RestController
@RequestMapping("/api/admin/synonyms")
@RequiredArgsConstructor
public class SynonymController {

    public record SynonymBody(List<String> rules) {
    }

    private final SynonymService service;
    private final IndexDefinitionService definitionService;

    @Operation(summary = "동의어 규칙 조회")
    @GetMapping
    public SynonymBody get(@RequestParam(required = false) String index) {
        return new SynonymBody(service.get(definitionService.resolve(index)));
    }

    @Operation(summary = "동의어 규칙 저장(전체 교체)",
            description = "한 줄에 하나: 'a, b, c'(서로 동의) 또는 'a => b'(a를 b로 변환). 저장 즉시 검색에 반영됩니다. "
                    + "단, 동의어 분석기가 없는 인덱스는 전체 색인을 1회 해야 합니다.")
    @PutMapping
    public SynonymBody put(@RequestParam(required = false) String index, @RequestBody SynonymBody body) {
        return new SynonymBody(service.put(definitionService.resolve(index), body.rules()));
    }
}
