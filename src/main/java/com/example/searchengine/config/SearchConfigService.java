package com.example.searchengine.config;

import com.example.searchengine.admin.AdminException;
import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.MappingGenerator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchConfigService {

    public static final String KEY_SEARCH_PROFILE = "search_profile";
    public static final String KEY_INDEX_SETTINGS = "index_settings";
    public static final String KEY_INDEX_MAPPINGS = "index_mappings";

    private final SearchConfigRepository repository;
    private final ObjectMapper objectMapper;

    /** 기본 인덱스(products)는 기존 키를 그대로 쓰고, 나머지는 "키:이름"으로 저장한다. */
    private static String key(String base, IndexDefinition def) {
        return "products".equals(def.name()) ? base : base + ":" + def.name();
    }

    public SearchProfile getSearchProfile(IndexDefinition def) {
        return repository.findById(key(KEY_SEARCH_PROFILE, def))
                .map(e -> readProfile(e.getConfigValue(), def))
                .orElseGet(() -> SearchProfile.defaults(def))
                .normalized(def);
    }

    @Transactional
    public SearchProfile saveSearchProfile(IndexDefinition def, SearchProfile profile) {
        SearchProfile normalized = (profile == null ? SearchProfile.defaults(def) : profile).normalized(def);
        if (normalized.boosts().values().stream().allMatch(v -> v == 0)) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "검색 필드를 하나 이상 선택하세요 (가중치 > 0).");
        }
        writeJson(key(KEY_SEARCH_PROFILE, def), normalized);
        return normalized;
    }

    public IndexConfigView getIndexConfig(IndexDefinition def) {
        return toIndexView(getIndexSettingsJson(def), getIndexMappingsJson(def));
    }

    /** 정의의 필드가 바뀌면 저장된 mappings 덮어쓰기를 지워 정의에서 다시 생성되게 한다. */
    @Transactional
    public void resetMappingsOverride(IndexDefinition def) {
        repository.deleteById(key(KEY_INDEX_MAPPINGS, def));
    }

    /**
     * 색인 설정 저장. applyForm=true면 폼 값(nori/ngram/샤드)을 settings JSON에 merge한 뒤 저장.
     * applyForm=false면 JSON 원문을 그대로 저장하고 폼 필드는 무시(JSON 우선).
     */
    @Transactional
    public IndexConfigView saveIndexConfig(IndexDefinition def, IndexConfigView view, boolean applyForm) {
        if (view == null) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "색인 설정 본문이 비어 있습니다.");
        }
        String settingsJson;
        String mappingsJson;
        try {
            mappingsJson = pretty(parseObject(view.mappingsJson(), "mappings"));
            ObjectNode settings = parseObject(view.settingsJson(), "settings");
            if (applyForm) {
                mergeFormIntoSettings(settings, view);
            }
            settingsJson = pretty(settings);
            // mappings 필수 키 점검
            if (!settings.has("analysis") && !settings.has("index")) {
                throw new AdminException(HttpStatus.BAD_REQUEST, "settings JSON에 index 또는 analysis가 필요합니다.");
            }
            if (!parseObject(mappingsJson, "mappings").has("properties")) {
                throw new AdminException(HttpStatus.BAD_REQUEST, "mappings JSON에 properties가 필요합니다.");
            }
        } catch (AdminException e) {
            throw e;
        } catch (Exception e) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "JSON 형식이 올바르지 않습니다: " + e.getMessage());
        }
        saveRaw(key(KEY_INDEX_SETTINGS, def), settingsJson);
        saveRaw(key(KEY_INDEX_MAPPINGS, def), mappingsJson);
        return toIndexView(settingsJson, mappingsJson);
    }

    public String getIndexSettingsJson(IndexDefinition def) {
        return getOrDefault(key(KEY_INDEX_SETTINGS, def), () -> readClasspath("elasticsearch/default-settings.json"));
    }

    public String getIndexMappingsJson(IndexDefinition def) {
        return getOrDefault(key(KEY_INDEX_MAPPINGS, def), () -> {
            try {
                return objectMapper.writeValueAsString(MappingGenerator.mappings(def));
            } catch (Exception e) {
                throw new IllegalStateException("mappings 생성 실패", e);
            }
        });
    }

    /** multi_match fields 인자용 "name^3" 목록. 가중치 0은 제외. */
    public List<String> searchFields(IndexDefinition def) {
        SearchProfile p = getSearchProfile(def);
        List<String> fields = new ArrayList<>();
        p.boosts().forEach((field, boost) -> {
            if (boost != null && boost > 0) {
                if (boost == 1.0) {
                    fields.add(field);
                } else if (boost == Math.floor(boost)) {
                    fields.add(field + "^" + boost.longValue());
                } else {
                    fields.add(field + "^" + boost);
                }
            }
        });
        return fields;
    }

    private IndexConfigView toIndexView(String settingsJson, String mappingsJson) {
        try {
            JsonNode s = objectMapper.readTree(settingsJson);
            String mode = text(s, "/analysis/tokenizer/nori_mixed/decompound_mode", "mixed");
            int minGram = intVal(s, "/analysis/filter/autocomplete_edge_ngram/min_gram", 1);
            int maxGram = intVal(s, "/analysis/filter/autocomplete_edge_ngram/max_gram", 20);
            int shards = intVal(s, "/index/number_of_shards", 1);
            int replicas = intVal(s, "/index/number_of_replicas", 0);
            if (!List.of("none", "discard", "mixed").contains(mode)) {
                mode = "mixed";
            }
            return new IndexConfigView(pretty(s), pretty(objectMapper.readTree(mappingsJson)),
                    mode, minGram, maxGram, shards, replicas);
        } catch (Exception e) {
            throw new AdminException(HttpStatus.INTERNAL_SERVER_ERROR, "색인 설정을 읽지 못했습니다.");
        }
    }

    private void mergeFormIntoSettings(ObjectNode settings, IndexConfigView view) {
        String mode = view.noriDecompoundMode();
        if (!List.of("none", "discard", "mixed").contains(mode)) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "nori decompound_mode는 none/discard/mixed 중 하나여야 합니다.");
        }
        int min = view.minGram();
        int max = view.maxGram();
        if (min < 1 || max < min || max > 50) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "edge_ngram 범위가 올바르지 않습니다 (1 ≤ min ≤ max ≤ 50).");
        }
        if (view.shards() < 1 || view.shards() > 10 || view.replicas() < 0 || view.replicas() > 2) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "샤드(1~10)/복제본(0~2) 범위를 확인하세요.");
        }
        ObjectNode index = objectNode(settings, "index");
        index.put("number_of_shards", view.shards());
        index.put("number_of_replicas", view.replicas());

        ObjectNode analysis = objectNode(settings, "analysis");
        ObjectNode tokenizer = objectNode(analysis, "tokenizer");
        ObjectNode nori = objectNode(tokenizer, "nori_mixed");
        nori.put("type", "nori_tokenizer");
        nori.put("decompound_mode", mode);

        ObjectNode filter = objectNode(analysis, "filter");
        ObjectNode ngram = objectNode(filter, "autocomplete_edge_ngram");
        ngram.put("type", "edge_ngram");
        ngram.put("min_gram", min);
        ngram.put("max_gram", max);
    }

    private ObjectNode objectNode(ObjectNode parent, String field) {
        JsonNode n = parent.get(field);
        if (n instanceof ObjectNode on) {
            return on;
        }
        ObjectNode created = objectMapper.createObjectNode();
        parent.set(field, created);
        return created;
    }

    private ObjectNode parseObject(String json, String label) throws IOException {
        if (json == null || json.isBlank()) {
            throw new AdminException(HttpStatus.BAD_REQUEST, label + " JSON이 비어 있습니다.");
        }
        JsonNode node = objectMapper.readTree(json);
        if (!(node instanceof ObjectNode on)) {
            throw new AdminException(HttpStatus.BAD_REQUEST, label + " JSON은 객체여야 합니다.");
        }
        return on;
    }

    private String getOrDefault(String key, java.util.function.Supplier<String> fallback) {
        return repository.findById(key)
                .map(SearchConfigEntity::getConfigValue)
                .orElseGet(fallback);
    }

    private void writeJson(String key, Object value) {
        try {
            saveRaw(key, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value));
        } catch (Exception e) {
            throw new AdminException(HttpStatus.INTERNAL_SERVER_ERROR, "설정 저장에 실패했습니다.");
        }
    }

    private void saveRaw(String key, String value) {
        SearchConfigEntity entity = repository.findById(key).orElseGet(() -> new SearchConfigEntity(key, value));
        entity.updateValue(value);
        repository.save(entity);
    }

    private SearchProfile readProfile(String json, IndexDefinition def) {
        try {
            return objectMapper.readValue(json, SearchProfile.class);
        } catch (Exception e) {
            log.warn("search_profile 파싱 실패, 기본값 사용: {}", e.getMessage());
            return SearchProfile.defaults(def);
        }
    }

    private String readClasspath(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("classpath 리소스 로드 실패: " + path, e);
        }
    }

    private String pretty(JsonNode node) throws Exception {
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(node);
    }

    private static String text(JsonNode root, String pointer, String fallback) {
        JsonNode n = root.at(pointer);
        return n.isMissingNode() || n.isNull() ? fallback : n.asText(fallback);
    }

    private static int intVal(JsonNode root, String pointer, int fallback) {
        JsonNode n = root.at(pointer);
        return n.isMissingNode() || !n.isNumber() ? fallback : n.asInt(fallback);
    }
}
