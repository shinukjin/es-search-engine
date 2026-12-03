package com.example.searchengine.search;

import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import com.example.searchengine.config.SearchConfigService;
import com.example.searchengine.config.SearchProfile;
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
    private final SearchConfigService searchConfigService;

    /** 현재 검색 프로파일의 필드^가중치 목록 (디버그 화면 표시용). */
    public List<String> searchFields() {
        return searchConfigService.searchFields();
    }

    public SearchProfile currentProfile() {
        return searchConfigService.getSearchProfile();
    }

    /** 검색 프로파일 기반 상품 쿼리. 검색 API와 디버그가 동일하게 사용. */
    public Query productQuery(String keyword) {
        SearchProfile p = searchConfigService.getSearchProfile();
        List<String> fields = searchConfigService.searchFields();
        Operator op = "and".equals(p.operator()) ? Operator.And : Operator.Or;
        TextQueryType type = switch (p.multiMatchType()) {
            case "most_fields" -> TextQueryType.MostFields;
            case "cross_fields" -> TextQueryType.CrossFields;
            default -> TextQueryType.BestFields;
        };
        return Query.of(q -> q.multiMatch(m -> {
            m.query(keyword).fields(fields).operator(op).type(type);
            if (p.minimumShouldMatch() != null && !p.minimumShouldMatch().isBlank()) {
                m.minimumShouldMatch(p.minimumShouldMatch());
            }
            if (!"off".equals(p.fuzziness())) {
                m.fuzziness(p.fuzziness());
            }
            return m;
        }));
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
