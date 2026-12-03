package com.example.searchengine.source;

import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.product.Product;
import com.example.searchengine.product.ProductRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/** 내장 샘플: MSSQL products 테이블(JPA). S2에서 범용 JDBC 커넥터로 대체될 예정. */
@Component
@RequiredArgsConstructor
public class ProductJpaSource implements SourceConnector {

    private final ProductRepository productRepository;

    @Override
    public String type() {
        return "product-jpa";
    }

    @Override
    public long count(IndexDefinition def) {
        return productRepository.count();
    }

    @Override
    public void forEachBatch(IndexDefinition def, int batchSize, Consumer<List<Map<String, Object>>> sink) {
        int page = 0;
        Page<Product> chunk;
        do {
            chunk = productRepository.findAll(PageRequest.of(page++, batchSize));
            List<Map<String, Object>> docs = chunk.getContent().stream().map(this::toDoc).toList();
            if (!docs.isEmpty()) {
                sink.accept(docs);
            }
        } while (chunk.hasNext());
    }

    private Map<String, Object> toDoc(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(p.getId()));
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("brand", p.getBrand());
        m.put("category", p.getCategory());
        m.put("price", p.getPrice());
        return m;
    }
}
