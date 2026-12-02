package com.example.searchengine.search;

import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SearchService {

    private final ElasticsearchOperations elasticsearchOperations;

    public SearchResult search(String keyword, int size) {
        long start = System.currentTimeMillis();

        NativeQuery query = NativeQuery.builder()
                .withQuery(q -> q.multiMatch(m -> m
                        .query(keyword)
                        .fields("name^3", "brand^2", "description", "category")))
                .withMaxResults(size)
                .withTrackTotalHits(true)
                .build();

        SearchHits<ProductDocument> hits = elasticsearchOperations.search(query, ProductDocument.class);
        List<ProductDocument> items = hits.getSearchHits().stream().map(SearchHit::getContent).toList();

        return new SearchResult(keyword, hits.getTotalHits(), System.currentTimeMillis() - start, items);
    }

    /** name.autocomplete(edge_ngram) 필드로 상품명 후보를 반환한다. */
    public List<String> autocomplete(String keyword, int size) {
        NativeQuery query = NativeQuery.builder()
                .withQuery(q -> q.match(m -> m
                        .field("name.autocomplete")
                        .query(keyword)
                        .operator(Operator.And)))
                .withMaxResults(size)
                .build();

        return elasticsearchOperations.search(query, ProductDocument.class).getSearchHits().stream()
                .map(hit -> hit.getContent().getName())
                .distinct()
                .toList();
    }
}
