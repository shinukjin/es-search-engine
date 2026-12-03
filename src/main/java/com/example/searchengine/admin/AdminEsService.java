package com.example.searchengine.admin;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.explain.Explanation;
import co.elastic.clients.elasticsearch.core.explain.ExplanationDetail;
import co.elastic.clients.elasticsearch._types.aggregations.CalendarInterval;
import com.example.searchengine.definition.FieldDef;
import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.source.SourceRegistry;
import com.example.searchengine.search.SearchService;
import com.example.searchengine.searchlog.SearchLogDocument;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 관리 화면용 ES 조회 모음. 모두 읽기 전용이다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminEsService {

    private static final String LOG_INDEX = SearchLogDocument.INDEX_NAME;

    private final ElasticsearchClient client;
    private final SourceRegistry sourceRegistry;
    private final SearchService searchService;

    public DashboardResponse dashboard(IndexDefinition def) {
        final String INDEX = def.esIndex();
        long dbCount = sourceRegistry.get(def.sourceType()).count(def);
        try {
            String version = client.info().version().number();
            String clusterStatus = client.cluster().health().status().jsonValue();
            boolean noriInstalled = client.cat().plugins().plugins().stream()
                    .anyMatch(p -> "analysis-nori".equals(p.component()));
            boolean indexExists = client.indices().exists(e -> e.index(INDEX)).value();
            boolean searchLogsExists = client.indices().exists(e -> e.index(LOG_INDEX)).value();

            Long docCount = null;
            Long storeBytes = null;
            Integer primaryShards = null;
            if (indexExists) {
                var primaries = client.indices().stats(s -> s.index(INDEX)).all().primaries();
                docCount = primaries.docs() != null ? primaries.docs().count() : null;
                storeBytes = primaries.store() != null ? primaries.store().sizeInBytes() : null;
                primaryShards = client.cluster().health(h -> h.index(INDEX)).activePrimaryShards();
            }
            Long searchLogsCount = null;
            if (searchLogsExists) {
                searchLogsCount = client.count(c -> c.index(LOG_INDEX)).count();
            }

            String syncStatus;
            String syncMessage;
            if (!indexExists) {
                syncStatus = "NOT_INDEXED";
                syncMessage = "아직 색인되지 않았습니다. '전체 색인 실행'을 눌러 주세요.";
            } else if (docCount != null && docCount == dbCount) {
                syncStatus = "IN_SYNC";
                syncMessage = "원본 데이터와 ES의 건수가 일치합니다.";
            } else {
                long diff = Math.abs(dbCount - (docCount == null ? 0 : docCount));
                syncStatus = "OUT_OF_SYNC";
                syncMessage = "원본 데이터와 ES의 건수가 " + diff + "건 다릅니다. 재색인이 필요합니다.";
            }

            return new DashboardResponse(true, version, clusterStatus, statusLabel(clusterStatus), indexExists,
                    docCount, storeBytes, primaryShards, noriInstalled, dbCount, syncStatus, syncMessage,
                    searchLogsExists, searchLogsCount);
        } catch (Exception e) {
            log.warn("대시보드 ES 조회 실패: {}", e.getMessage());
            return new DashboardResponse(false, null, null, "연결 불가", false,
                    null, null, null, false, dbCount, "UNKNOWN", "Elasticsearch에 연결할 수 없습니다.",
                    false, null);
        }
    }

    private static final List<AnalyzerInfo> ANALYZERS = List.of(
            new AnalyzerInfo("korean",
                    "일반 검색용. Nori 형태소 분석으로 단어를 나누고 소문자로 통일합니다. (name, description, brand 필드)",
                    "삼성 무선이어폰"),
            new AnalyzerInfo("autocomplete_index",
                    "자동완성 색인용. 단어를 앞에서부터 1~20자까지 잘라 모두 저장합니다. (name.autocomplete 필드, 색인 시)",
                    "삼성 무선"),
            new AnalyzerInfo("autocomplete_search",
                    "자동완성 검색용. 공백 기준으로만 나누고 소문자로 통일합니다. (name.autocomplete 필드, 검색 시)",
                    "삼성 무"));

    public List<AnalyzerInfo> analyzers() {
        return ANALYZERS;
    }

    /** 허용된 분석기로 문장을 분석한다. 인덱스에 정의된 분석기를 쓰므로 인덱스가 있어야 한다. */
    public AnalyzeResult analyze(IndexDefinition def, String analyzer, String text) {
        final String INDEX = def.esIndex();
        if (ANALYZERS.stream().noneMatch(a -> a.name().equals(analyzer))) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "지원하지 않는 분석기입니다: " + analyzer);
        }
        try {
            if (!client.indices().exists(e -> e.index(INDEX)).value()) {
                throw new AdminException(HttpStatus.CONFLICT, "'" + def.name() + "' 인덱스가 없습니다. 먼저 전체 색인을 실행해 주세요.");
            }
            var response = client.indices().analyze(a -> a.index(INDEX).analyzer(analyzer).text(text));
            List<AnalyzeResult.TokenInfo> tokens = response.tokens().stream()
                    .map(t -> new AnalyzeResult.TokenInfo(
                            t.token(), (int) t.position(), (int) t.startOffset(), (int) t.endOffset(), t.type()))
                    .toList();
            return new AnalyzeResult(analyzer, text, tokens);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            log.warn("분석기 테스트 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "Elasticsearch 분석 요청에 실패했습니다.");
        }
    }

    /** 현재 인덱스의 실제 매핑/설정 원본을 JSON 문자열로 반환한다. 해석은 화면에서 한다. */
    public MappingResult mapping(IndexDefinition def) {
        final String INDEX = def.esIndex();
        try {
            if (!client.indices().exists(e -> e.index(INDEX)).value()) {
                throw new AdminException(HttpStatus.CONFLICT, "'" + def.name() + "' 인덱스가 없습니다. 먼저 전체 색인을 실행해 주세요.");
            }
            var mapper = client._jsonpMapper();
            String mapping = co.elastic.clients.json.JsonpUtils.toJsonString(
                    client.indices().getMapping(m -> m.index(INDEX)), mapper);
            String settings = co.elastic.clients.json.JsonpUtils.toJsonString(
                    client.indices().getSettings(s -> s.index(INDEX)), mapper);
            return new MappingResult(INDEX, mapping, settings);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            log.warn("매핑 조회 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "Elasticsearch 매핑 조회에 실패했습니다.");
        }
    }

    /** search_logs 일별 검색량·인기 검색어·0건 비율. */
    public SearchLogAnalysisResult searchLogAnalysis(int days) {
        try {
            if (!client.indices().exists(e -> e.index(LOG_INDEX)).value()) {
                throw new AdminException(HttpStatus.CONFLICT, "search_logs 인덱스가 없습니다. 앱을 재시작해 시드를 채워 주세요.");
            }
            Instant from = Instant.now().minus(days, ChronoUnit.DAYS);
            var r = client.search(s -> s.index(LOG_INDEX).size(0).trackTotalHits(t -> t.enabled(true))
                    .query(q -> q.range(rq -> rq.date(d -> d.field("searchedAt").gte(from.toString()))))
                    .aggregations("daily", a -> a.dateHistogram(h -> h.field("searchedAt")
                            .calendarInterval(CalendarInterval.Day).format("yyyy-MM-dd").minDocCount(0)))
                    .aggregations("top", a -> a.terms(t -> t.field("keyword").size(20)))
                    .aggregations("zero", a -> a.filter(f -> f.term(t -> t.field("zeroResult").value(true)))),
                    Void.class);

            long total = r.hits().total() == null ? 0 : r.hits().total().value();
            long zeroCount = r.aggregations().get("zero").filter().docCount();
            double zeroRate = total == 0 ? 0 : (double) zeroCount / total;
            List<SearchLogAnalysisResult.Bucket> daily = r.aggregations().get("daily").dateHistogram()
                    .buckets().array().stream()
                    .map(b -> new SearchLogAnalysisResult.Bucket(
                            b.keyAsString() != null ? b.keyAsString() : String.valueOf(b.key()), b.docCount()))
                    .toList();
            List<SearchLogAnalysisResult.Bucket> top = r.aggregations().get("top").sterms().buckets().array()
                    .stream()
                    .map(b -> new SearchLogAnalysisResult.Bucket(b.key().stringValue(), b.docCount()))
                    .toList();
            return new SearchLogAnalysisResult(days, total, zeroCount, zeroRate, daily, top);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            log.warn("검색 로그 분석 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "search_logs 분석 조회에 실패했습니다.");
        }
    }

    /** 카테고리/브랜드 terms 집계와 가격 histogram 집계. */
    public StatsResult stats(IndexDefinition def) {
        final String INDEX = def.esIndex();
        try {
            if (!client.indices().exists(e -> e.index(INDEX)).value()) {
                throw new AdminException(HttpStatus.CONFLICT, "'" + def.name() + "' 인덱스가 없습니다. 먼저 전체 색인을 실행해 주세요.");
            }
            FieldDef tag = def.fieldByRole("tag").orElse(null);
            FieldDef sub = def.fieldByRole("subtitle").orElse(null);
            FieldDef price = def.fieldByRole("price").orElse(null);
            String tagField = aggField(tag);
            String subField = aggField(sub);
            String priceField = price != null && !"text".equals(price.type()) && !"keyword".equals(price.type()) ? price.name() : null;
            // 가격 구간은 최소/최대로 보기 좋은 크기(1, 2, 5 × 10^n)를 정해 약 10개 구간으로 나눈다.
            final double interval = priceField == null ? 1.0 : niceInterval(client, INDEX, priceField);
            var r = client.search(s -> {
                s.index(INDEX).size(0).trackTotalHits(t -> t.enabled(true));
                if (tagField != null) {
                    s.aggregations("cat", a -> a.terms(t -> t.field(tagField).size(20)));
                }
                if (subField != null) {
                    s.aggregations("brand", a -> a.terms(t -> t.field(subField).size(10)));
                }
                if (priceField != null) {
                    s.aggregations("price", a -> a.histogram(h -> h.field(priceField).interval(interval)));
                }
                return s;
            }, Void.class);
            List<StatsResult.Bucket> cats = termBuckets(r.aggregations().get("cat"));
            List<StatsResult.Bucket> brands = termBuckets(r.aggregations().get("brand"));
            List<StatsResult.Bucket> prices = r.aggregations().get("price") == null ? List.of()
                    : r.aggregations().get("price").histogram().buckets().array().stream()
                            .map(b -> new StatsResult.Bucket(String.valueOf((long) b.key()), b.docCount())).toList();
            return new StatsResult(r.hits().total() == null ? 0 : r.hits().total().value(), cats, brands, prices,
                    tagField == null ? null : tag.name(), subField == null ? null : sub.name(),
                    priceField == null ? null : price.name(), interval);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            log.warn("통계 조회 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "Elasticsearch 통계 조회에 실패했습니다.");
        }
    }

    private static double niceInterval(ElasticsearchClient client, String index, String field) {
        try {
            var r = client.search(s -> s.index(index).size(0).aggregations("st", a -> a.stats(t -> t.field(field))), Void.class);
            var st = r.aggregations().get("st").stats();
            double range = st.max() - st.min();
            if (Double.isNaN(range) || Double.isInfinite(range) || range <= 0) {
                return 1.0;
            }
            double raw = range / 10.0;
            double pow = Math.pow(10, Math.floor(Math.log10(raw)));
            for (double m : new double[] {1, 2, 5, 10}) {
                if (m * pow >= raw) {
                    return m * pow;
                }
            }
            return 10 * pow;
        } catch (Exception e) {
            return 1.0;
        }
    }

    /** 집계에 쓸 필드명. keyword는 그대로, text는 keyword 서브필드가 있을 때만. */
    private static String aggField(FieldDef f) {
        if (f == null) {
            return null;
        }
        if ("keyword".equals(f.type())) {
            return f.name();
        }
        return "text".equals(f.type()) && f.keyword() ? f.name() + ".keyword" : null;
    }

    private static List<StatsResult.Bucket> termBuckets(co.elastic.clients.elasticsearch._types.aggregations.Aggregate agg) {
        if (agg == null) {
            return List.of();
        }
        return agg.sterms().buckets().array().stream()
                .map(b -> new StatsResult.Bucket(b.key().stringValue(), b.docCount())).toList();
    }

    private static Object value(Map<String, Object> doc, FieldDef f) {
        return doc == null || f == null ? null : doc.get(f.name());
    }

    private static final Pattern WEIGHT_FIELD = Pattern.compile("^weight\\(([^:]+):");

    /** 검색 API와 같은 쿼리를 explain=true로 실행해 결과별 점수 구성을 분석한다. */
    public DebugResult debug(IndexDefinition def, String keyword, int size) {
        final String INDEX = def.esIndex();
        try {
            if (!client.indices().exists(e -> e.index(INDEX)).value()) {
                throw new AdminException(HttpStatus.CONFLICT, "'" + def.name() + "' 인덱스가 없습니다. 먼저 전체 색인을 실행해 주세요.");
            }
            var response = client.search(s -> s
                    .index(INDEX)
                    .query(searchService.query(def, keyword))
                    .size(size)
                    .explain(true)
                    .trackTotalHits(t -> t.enabled(true)), Map.class);

            Map<String, Double> boosts = fieldBoosts(def);
            FieldDef titleF = def.fieldByRole("title").orElse(null);
            FieldDef subF = def.fieldByRole("subtitle").orElse(null);
            FieldDef tagF = def.fieldByRole("tag").orElse(null);
            FieldDef priceF = def.fieldByRole("price").orElse(null);
            List<DebugResult.DebugHit> hits = response.hits().hits().stream().map(hit -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> doc = (Map<String, Object>) hit.source();
                DebugResult.ExplainNode tree = hit.explanation() == null ? null : toNode(hit.explanation());
                List<DebugResult.FieldScore> fieldScores = fieldScores(tree, boosts);
                double score = hit.score() == null ? 0 : hit.score();
                Object priceV = value(doc, priceF);
                return new DebugResult.DebugHit(hit.id(),
                        str(value(doc, titleF)), str(value(doc, subF)), str(value(doc, tagF)),
                        priceV instanceof Number n ? n.longValue() : null,
                        score, fieldScores, summarize(fieldScores), tree);
            }).toList();

            long total = response.hits().total() == null ? hits.size() : response.hits().total().value();
            return new DebugResult(keyword, total, searchService.searchFields(def), hits);
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            log.warn("검색 디버그 실패: {}", e.getMessage());
            throw new AdminException(HttpStatus.BAD_GATEWAY, "Elasticsearch 검색 요청에 실패했습니다.");
        }
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private Map<String, Double> fieldBoosts(IndexDefinition def) {
        Map<String, Double> boosts = new LinkedHashMap<>();
        for (String f : searchService.searchFields(def)) {
            int idx = f.indexOf('^');
            boosts.put(idx < 0 ? f : f.substring(0, idx), idx < 0 ? 1.0 : Double.parseDouble(f.substring(idx + 1)));
        }
        return boosts;
    }

    private DebugResult.ExplainNode toNode(Explanation e) {
        return new DebugResult.ExplainNode(e.description(), e.value(),
                e.details().stream().map(this::toNode).toList());
    }

    private DebugResult.ExplainNode toNode(ExplanationDetail d) {
        return new DebugResult.ExplainNode(d.description(), d.value(),
                d.details().stream().map(this::toNode).toList());
    }

    /** explain 트리에서 'weight(필드:단어 ...)' 노드를 찾아 필드별로 점수를 합산한다. 가중치(boost)는 이미 반영된 값이다. */
    private List<DebugResult.FieldScore> fieldScores(DebugResult.ExplainNode root, Map<String, Double> boosts) {
        if (root == null) return List.of();
        Map<String, Double> sums = new LinkedHashMap<>();
        collectWeights(root, sums);
        double max = sums.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        return sums.entrySet().stream()
                .map(en -> new DebugResult.FieldScore(en.getKey(), boosts.getOrDefault(en.getKey(), 1.0),
                        en.getValue(), en.getValue() == max))
                .sorted((a, b) -> Double.compare(b.score(), a.score()))
                .toList();
    }

    private void collectWeights(DebugResult.ExplainNode node, Map<String, Double> sums) {
        Matcher m = WEIGHT_FIELD.matcher(node.description());
        if (m.find()) {
            sums.merge(m.group(1), node.value(), Double::sum);
            return;
        }
        node.details().forEach(child -> collectWeights(child, sums));
    }

    private String summarize(List<DebugResult.FieldScore> scores) {
        if (scores.isEmpty()) {
            return "필드별 점수를 분석하지 못했습니다. 아래 원본 계산 내역을 확인하세요.";
        }
        DebugResult.FieldScore top = scores.get(0);
        String matched = scores.stream().map(DebugResult.FieldScore::field).collect(Collectors.joining(", "));
        return "일치한 필드: " + matched + ". '" + top.field() + "' 필드의 점수("
                + String.format("%.2f", top.score()) + ", 가중치 x" + trim(top.boost()) + ")가 최종 점수를 결정했습니다.";
    }

    private String trim(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private String statusLabel(String status) {
        return switch (status) {
            case "green" -> "정상";
            case "yellow" -> "주의";
            case "red" -> "위험";
            default -> status;
        };
    }
}
