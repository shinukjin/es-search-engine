package com.example.searchengine.index;

import com.example.searchengine.definition.IndexDefinitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Index Admin", description = "색인 관리")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class IndexController {

    private final IndexService indexService;
    private final IndexDefinitionService definitionService;

    @Operation(summary = "인덱스 전체 색인",
            description = "정의된 ES 인덱스를 삭제 후 재생성하고 데이터 소스의 전체 데이터를 bulk 색인합니다.")
    @PostMapping("/indexes/{name}/reindex")
    public IndexResult reindex(@PathVariable String name) {
        return indexService.reindex(definitionService.get(name));
    }

    @Operation(summary = "기본 인덱스 전체 색인 (호환)", description = "기본 인덱스(기존: products)를 전체 색인합니다.")
    @PostMapping("/index/products")
    public IndexResult reindexProducts() {
        return indexService.reindexAll();
    }
}
