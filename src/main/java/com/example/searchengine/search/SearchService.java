package com.example.searchengine.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import com.example.searchengine.admin.AdminException;
import com.example.searchengine.config.SearchConfigService;
import com.example.searchengine.config.SearchProfile;
import com.example.searchengine.definition.FieldDef;
import com.example.searchengine.definition.IndexDefinition;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchService {

    /** ES 기본 index.max_result_window. from+size 가 이 값을 넘으면 ES가 거절한다. */
    private static final int MAX_WINDOW = 10_000;

    private final ElasticsearchClient client;
    private final SearchConfigService searchConfigService;

    /** 현재 검색 프로파일의 필드^가중치 목록 (디버그 화면 표시용). */
    public List<String> searchFields(IndexDefinition def) {
        return searchConfigService.searchFields(def);
    }

    /** 검색 프로파일 기반 쿼리. 검색 API와 디버그가 동일하게 사용. */
    public Query query(IndexDefinition def, String keyword) {
        SearchProfile p = searchConfigService.getSearchProfile(def);
        List<String> fields = searchConfigService.searchFields(def);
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

    @SuppressWarnings("unchecked")
    public SearchResult search(IndexDefinition def, String keyword, int page, int size, Map<String, List<String>> filters) {
        long start = System.currentTimeMillis();
        long from = (long) (page - 1) * size;
        if (from + size > MAX_WINDOW) {
            throw new AdminException(HttpStatus.BAD_REQUEST,
                    "너무 뒤쪽 페이지입니다. 최대 " + MAX_WINDOW + "번째 결과까지 조회할 수 있습니다. 검색어를 좁혀 보세요.");
        }
        Map<String, co.elastic.clients.elasticsearch._types.aggregations.Aggregation> aggs = new LinkedHashMap<>();
        for (FieldDef f : facetFields(def)) {
            String target = facetTarget(f);
            aggs.put(f.name(), co.elastic.clients.elasticsearch._types.aggregations.Aggregation.of(
                    a -> a.terms(t -> t.field(target).size(FACET_SIZE))));
        }
        try {
            var response = client.search(s -> s.index(def.esIndex())
                    .query(withFilters(def, query(def, keyword), filters))
                    .from((int) from)
                    .size(size)
                    .aggregations(aggs)
                    .highlight(highlight(def))
                    .trackTotalHits(t -> t.enabled(true)), Map.class);
            List<Map<String, Object>> items = response.hits().hits().stream().map(hit -> {
                Map<String, Object> doc = new LinkedHashMap<>();
                doc.put("id", hit.id());
                if (hit.source() != null) {
                    doc.putAll((Map<String, Object>) hit.source());
                }
                if (hit.highlight() != null && !hit.highlight().isEmpty()) {
                    doc.put("_highlight", hit.highlight());
                }
                return doc;
            }).toList();
            long total = response.hits().total() == null ? items.size() : response.hits().total().value();
            return new SearchResult(def.name(), keyword, total, System.currentTimeMillis() - start, page, size, def.roleMap(), items,
                    facets(def, response.aggregations()));
        } catch (ElasticsearchException e) {
            throw esError(def, e);
        } catch (IOException e) {
            log.warn("검색 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "검색 서버에 연결하지 못했습니다.");
        }
    }

    private static final int FACET_SIZE = 10;

    /** 검색 대상 text 필드의 일치 부분을 &lt;mark&gt;로 감싼다. 값은 HTML 이스케이프된다. title/subtitle은 전체, 그 외는 한 구절. */
    private co.elastic.clients.elasticsearch.core.search.Highlight highlight(IndexDefinition def) {
        return co.elastic.clients.elasticsearch.core.search.Highlight.of(h -> {
            h.encoder(co.elastic.clients.elasticsearch.core.search.HighlighterEncoder.Html)
                    .preTags("<mark>").postTags("</mark>");
            for (FieldDef f : def.fields()) {
                if (!"text".equals(f.type()) || !f.searchable()) {
                    continue;
                }
                boolean whole = "title".equals(f.roleOrNone()) || "subtitle".equals(f.roleOrNone());
                var hf = co.elastic.clients.elasticsearch.core.search.HighlightField.of(x -> whole
                        ? x.numberOfFragments(0)
                        : x.numberOfFragments(1).fragmentSize(160));
                h.fields(co.elastic.clients.util.NamedValue.of(f.name(), hf));
            }
            return h;
        });
    }

    /** 필터/집계 대상: tag, subtitle 역할이면서 keyword 로 집계 가능한 필드. */
    public List<FieldDef> facetFields(IndexDefinition def) {
        return def.fields().stream()
                .filter(f -> "tag".equals(f.roleOrNone()) || "subtitle".equals(f.roleOrNone()))
                .filter(f -> "keyword".equals(f.type()) || ("text".equals(f.type()) && f.keyword()))
                .toList();
    }

    private String facetTarget(FieldDef f) {
        return "keyword".equals(f.type()) ? f.name() : f.name() + ".keyword";
    }

    private Query withFilters(IndexDefinition def, Query base, Map<String, List<String>> filters) {
        if (filters == null || filters.isEmpty()) {
            return base;
        }
        List<Query> terms = new java.util.ArrayList<>();
        for (FieldDef f : facetFields(def)) {
            List<String> values = filters.get(f.name());
            if (values == null || values.isEmpty()) {
                continue;
            }
            String target = facetTarget(f);
            terms.add(Query.of(q -> q.terms(t -> t.field(target).terms(v -> v.value(
                    values.stream().map(co.elastic.clients.elasticsearch._types.FieldValue::of).toList())))));
        }
        if (terms.isEmpty()) {
            return base;
        }
        return Query.of(q -> q.bool(b -> b.must(base).filter(terms)));
    }

    private List<SearchResult.Facet> facets(IndexDefinition def,
            Map<String, co.elastic.clients.elasticsearch._types.aggregations.Aggregate> aggs) {
        List<SearchResult.Facet> out = new java.util.ArrayList<>();
        for (FieldDef f : facetFields(def)) {
            var agg = aggs.get(f.name());
            if (agg == null || !agg.isSterms()) {
                continue;
            }
            List<SearchResult.Bucket> buckets = agg.sterms().buckets().array().stream()
                    .map(b -> new SearchResult.Bucket(b.key().stringValue(), b.docCount())).toList();
            if (!buckets.isEmpty()) {
                out.add(new SearchResult.Facet(f.name(), buckets));
            }
        }
        return out;
    }

    /** 자동완성 서브필드(edge_ngram)로 title 후보를 반환한다. 자동완성 필드가 없으면 빈 목록. */
    @SuppressWarnings("unchecked")
    public List<String> autocomplete(IndexDefinition def, String keyword, int size) {
        FieldDef field = def.autocompleteField().orElse(null);
        if (field == null) {
            return List.of();
        }
        try {
            var response = client.search(s -> s.index(def.esIndex())
                    .query(q -> q.match(m -> m.field(field.name() + ".autocomplete").query(keyword).operator(Operator.And)))
                    .size(size), Map.class);
            return response.hits().hits().stream()
                    .map(h -> h.source() == null ? null : ((Map<String, Object>) h.source()).get(field.name()))
                    .filter(v -> v != null)
                    .map(Object::toString)
                    .distinct()
                    .toList();
        } catch (ElasticsearchException e) {
            throw esError(def, e);
        } catch (IOException e) {
            log.warn("자동완성 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "검색 서버에 연결하지 못했습니다.");
        }
    }

    private AdminException esError(IndexDefinition def, ElasticsearchException e) {
        if (e.status() == 404) {
            return new AdminException(HttpStatus.CONFLICT, "'" + def.name() + "' 인덱스가 아직 색인되지 않았습니다. 먼저 전체 색인을 실행하세요.");
        }
        log.warn("ES 오류: {}", e.getMessage());
        return new AdminException(HttpStatus.BAD_GATEWAY, "검색 요청에 실패했습니다.");
    }
}
