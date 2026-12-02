package com.example.searchengine.index;

import com.example.searchengine.product.Product;
import com.example.searchengine.product.ProductRepository;
import com.example.searchengine.search.ProductDocument;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class IndexService {

    private static final int CHUNK_SIZE = 500;

    private final ProductRepository productRepository;
    private final ElasticsearchOperations elasticsearchOperations;

    /** 인덱스를 삭제 후 재생성하고 MSSQL의 전체 상품을 bulk 색인한다. */
    public IndexResult reindexAll() {
        long start = System.currentTimeMillis();

        IndexOperations indexOps = elasticsearchOperations.indexOps(ProductDocument.class);
        if (indexOps.exists()) {
            indexOps.delete();
        }
        indexOps.createWithMapping();

        long indexed = 0;
        int page = 0;
        Page<Product> chunk;
        do {
            chunk = productRepository.findAll(PageRequest.of(page++, CHUNK_SIZE));
            List<ProductDocument> documents = chunk.getContent().stream().map(this::toDocument).toList();
            if (!documents.isEmpty()) {
                elasticsearchOperations.save(documents);
                indexed += documents.size();
            }
        } while (chunk.hasNext());

        indexOps.refresh();
        long tookMs = System.currentTimeMillis() - start;
        log.info("전체 색인 완료: {}건, {}ms", indexed, tookMs);
        return new IndexResult(indexed, tookMs);
    }

    private ProductDocument toDocument(Product p) {
        return ProductDocument.builder()
                .id(String.valueOf(p.getId()))
                .name(p.getName())
                .description(p.getDescription())
                .brand(p.getBrand())
                .category(p.getCategory())
                .price(p.getPrice())
                .build();
    }
}
