package com.example.searchengine.search;

import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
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

    /** 검색 필드와 가중치. 검색 디버그 화면도 같은 값을 쓴다. */
    public static final List<String> SEARCH_FIELDS = List.of("name^3", "brand^2", "description", "category");

    /** 상품 검색 쿼리. 검색 API와 관리 화면의 검색 디버그가 같은 쿼리를 쓰도록 분리했다. */
    public static Query productQuery(String keyword) {
        return Query.of(q -> q.multiMatch(m -> m.query(keyword).fields(SEARCH_FIELDS)));
    }

    public SearchResult search(String keyword, int size) {
        long start = System.currentTimeMillis();

        NativeQuery query = NativeQuery.builder()
                .withQuery(productQuery(keyword))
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
