package com.example.searchengine.synonym;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch.synonyms.SynonymRule;
import com.example.searchengine.admin.AdminException;
import com.example.searchengine.definition.IndexDefinition;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 검색 시점 동의어 사전. ES Synonyms API의 동의어 세트를 인덱스별로 하나 두고,
 * 검색용 분석기(korean_search)가 이 세트를 참조한다. 세트를 수정하면 ES가 검색 분석기를 자동으로 다시 불러오므로
 * 사전 변경에는 재색인이 필요 없다. (분석기를 처음 붙이려면 전체 색인 1회 필요)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SynonymService {

    public static final String SEARCH_ANALYZER = "korean_search";
    private static final String FILTER = "synonym_search";
    private static final int MAX_RULES = 5000;

    private final ElasticsearchClient client;

    public String setId(IndexDefinition def) {
        return "synonyms-" + def.name().toLowerCase();
    }

    /** 규칙 목록. 세트가 아직 없으면 빈 목록. */
    public List<String> get(IndexDefinition def) {
        try {
            var res = client.synonyms().getSynonym(g -> g.id(setId(def)).size(MAX_RULES));
            return res.synonymsSet().stream().map(r -> r.synonyms()).toList();
        } catch (ElasticsearchException e) {
            if (e.status() == 404) {
                return List.of();
            }
            throw fail(e);
        } catch (IOException e) {
            throw unreachable(e);
        }
    }

    /** 규칙 전체를 교체한다. 형식: "a, b, c"(서로 동의) 또는 "a => b"(a를 b로 바꿈). */
    public List<String> put(IndexDefinition def, List<String> rules) {
        List<String> clean = new ArrayList<>();
        for (String r : rules == null ? List.<String>of() : rules) {
            String t = r == null ? "" : r.trim();
            if (t.isEmpty() || t.startsWith("#")) {
                continue;
            }
            if (t.length() > 500) {
                throw new AdminException(HttpStatus.BAD_REQUEST, "규칙이 너무 깁니다(500자 이하): " + t.substring(0, 30) + "…");
            }
            if (!t.contains(",") && !t.contains("=>")) {
                throw new AdminException(HttpStatus.BAD_REQUEST, "규칙 형식 오류: '" + t + "' — 'a, b' 또는 'a => b' 형식으로 쓰세요.");
            }
            clean.add(t);
        }
        if (clean.size() > MAX_RULES) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "규칙은 최대 " + MAX_RULES + "개입니다.");
        }
        try {
            List<SynonymRule> set = clean.stream().map(s -> SynonymRule.of(r -> r.synonyms(s))).toList();
            client.synonyms().putSynonym(p -> p.id(setId(def)).synonymsSet(set));
            return clean;
        } catch (ElasticsearchException e) {
            throw fail(e);
        } catch (IOException e) {
            throw unreachable(e);
        }
    }

    /** 색인 생성 전에 호출: 세트가 없으면 만들어 두고, settings/mappings에 동의어 검색 분석기를 붙인다. */
    @SuppressWarnings("unchecked")
    public void applyTo(IndexDefinition def, Map<String, Object> settings, Map<String, Object> mappings) {
        Map<String, Object> analysis = (Map<String, Object>) settings.get("analysis");
        if (analysis == null) {
            return;
        }
        Map<String, Object> analyzers = (Map<String, Object>) analysis.get("analyzer");
        if (analyzers == null || !(analyzers.get("korean") instanceof Map<?, ?> korean)) {
            return; // 사용자 정의 settings가 korean 분석기를 쓰지 않으면 건드리지 않는다
        }
        ensureSet(def);
        Map<String, Object> filters = (Map<String, Object>) analysis.computeIfAbsent("filter", k -> new LinkedHashMap<>());
        Map<String, Object> syn = new LinkedHashMap<>();
        syn.put("type", "synonym_graph");
        syn.put("synonyms_set", setId(def));
        syn.put("updateable", true);
        filters.put(FILTER, syn);
        Map<String, Object> search = new LinkedHashMap<>((Map<String, Object>) korean);
        List<Object> chain = new ArrayList<>((List<Object>) search.getOrDefault("filter", List.of()));
        chain.add(FILTER);
        search.put("filter", chain);
        analyzers.put(SEARCH_ANALYZER, search);

        Map<String, Object> props = (Map<String, Object>) mappings.get("properties");
        if (props != null) {
            props.forEach((name, p) -> {
                if (p instanceof Map<?, ?> m) {
                    Map<String, Object> field = (Map<String, Object>) m;
                    if ("text".equals(field.get("type")) && "korean".equals(field.get("analyzer"))
                            && !field.containsKey("search_analyzer")) {
                        field.put("search_analyzer", SEARCH_ANALYZER);
                    }
                }
            });
        }
    }

    private void ensureSet(IndexDefinition def) {
        try {
            client.synonyms().getSynonym(g -> g.id(setId(def)).size(1));
        } catch (ElasticsearchException e) {
            if (e.status() == 404) {
                try {
                    client.synonyms().putSynonym(p -> p.id(setId(def)).synonymsSet(List.of()));
                } catch (Exception ex) {
                    throw new AdminException(HttpStatus.BAD_GATEWAY, "동의어 세트를 만들지 못했습니다: " + ex.getMessage());
                }
                return;
            }
            throw fail(e);
        } catch (IOException e) {
            throw unreachable(e);
        }
    }

    private AdminException fail(ElasticsearchException e) {
        log.warn("동의어 API 오류: {}", e.getMessage());
        return new AdminException(HttpStatus.BAD_GATEWAY, "동의어 사전 처리에 실패했습니다: " + e.error().reason());
    }

    private AdminException unreachable(IOException e) {
        log.warn("동의어 API 연결 실패: {}", e.getMessage());
        return new AdminException(HttpStatus.BAD_GATEWAY, "검색 서버에 연결하지 못했습니다.");
    }
}
