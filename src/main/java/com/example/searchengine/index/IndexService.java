package com.example.searchengine.index;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.searchengine.admin.AdminException;
import com.example.searchengine.config.SearchConfigService;
import com.example.searchengine.product.Product;
import com.example.searchengine.product.ProductRepository;
import com.example.searchengine.search.ProductDocument;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class IndexService {

    private static final int CHUNK_SIZE = 500;
    private static final String INDEX = ProductDocument.INDEX_NAME;

    private final ProductRepository productRepository;
    private final ElasticsearchOperations elasticsearchOperations;
    private final ElasticsearchClient client;
    private final SearchConfigService searchConfigService;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    /** 저장된 settings/mappings로 인덱스를 재생성하고 MSSQL 전체 상품을 bulk 색인한다. */
    public IndexResult reindexAll() {
        long start = System.currentTimeMillis();
        try {
            String settingsJson = searchConfigService.getIndexSettingsJson();
            String mappingsJson = searchConfigService.getIndexMappingsJson();

            if (client.indices().exists(e -> e.index(INDEX)).value()) {
                client.indices().delete(d -> d.index(INDEX));
            }

            Map<String, Object> settings = objectMapper.readValue(settingsJson, Map.class);
            Map<String, Object> mappings = objectMapper.readValue(mappingsJson, Map.class);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("settings", settings);
            body.put("mappings", mappings);
            String createJson = objectMapper.writeValueAsString(body);

            client.indices().create(c -> c.index(INDEX).withJson(new StringReader(createJson)));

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

            IndexOperations indexOps = elasticsearchOperations.indexOps(ProductDocument.class);
            if (indexOps.exists()) {
                indexOps.refresh();
            }
            long tookMs = System.currentTimeMillis() - start;
            log.info("전체 색인 완료: {}건, {}ms", indexed, tookMs);
            return new IndexResult(indexed, tookMs);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            log.warn("전체 색인 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "색인에 실패했습니다: " + e.getMessage());
        }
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
