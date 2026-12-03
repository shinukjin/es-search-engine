package com.example.searchengine.index;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Index Admin", description = "색인 관리")
@RestController
@RequestMapping("/api/admin/index")
@RequiredArgsConstructor
public class IndexController {

    private final IndexService indexService;

    @Operation(summary = "상품 전체 색인",
            description = "products 인덱스를 삭제 후 재생성하고 MSSQL의 전체 상품을 bulk 색인합니다.")
    @PostMapping("/products")
    public IndexResult reindexProducts() {
        return indexService.reindexAll();
    }
}
