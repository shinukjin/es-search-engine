package com.example.searchengine.search;

import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.IndexDefinitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Search", description = "검색, 자동완성, 인기 검색어")
@RestController
@RequestMapping("/api/indexes")
@RequiredArgsConstructor
public class IndexListController {

    private final IndexDefinitionService definitionService;

    @Schema(description = "검색 가능한 인덱스")
    public record IndexSummary(String name, String label, boolean defaultIndex) {
    }

    @Operation(summary = "검색 가능한 인덱스 목록")
    @GetMapping
    public List<IndexSummary> list() {
        return definitionService.list().stream()
                .map(d -> new IndexSummary(d.name(), d.label(), d.defaultIndex())).toList();
    }
}
