package com.example.searchengine.index;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import com.example.searchengine.admin.AdminException;
import com.example.searchengine.config.SearchConfigService;
import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.IndexDefinitionService;
import com.example.searchengine.source.SourceConnector;
import com.example.searchengine.source.SourceRegistry;
import com.example.searchengine.sync.SyncStateService;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class IndexService {

    private static final int CHUNK_SIZE = 500;

    private final ElasticsearchClient client;
    private final SearchConfigService searchConfigService;
    private final IndexDefinitionService definitionService;
    private final SourceRegistry sourceRegistry;
    private final SyncStateService syncStateService;
    private final tools.jackson.databind.ObjectMapper objectMapper;
    private final com.example.searchengine.synonym.SynonymService synonymService;

    /** 기본 인덱스 전체 색인 (기존 /api/admin/index/products 호환). */
    public IndexResult reindexAll() {
        return reindex(definitionService.getDefault());
    }

    /** 인덱스 정의의 settings/mappings로 인덱스를 재생성하고 소스의 전체 데이터를 bulk 색인한다. */
    public IndexResult reindex(IndexDefinition def) {
        long start = System.currentTimeMillis();
        String index = def.esIndex();
        syncStateService.lock(def.name());
        try {
            SourceConnector source = sourceRegistry.get(def.sourceType());
            // 적재 도중 바뀐 행도 이후 증분에서 잡히도록, 적재 시작 전에 기준값을 읽는다.
            String cursor = source.currentCursor(def);

            Map<String, Object> settings = objectMapper.readValue(searchConfigService.getIndexSettingsJson(def), Map.class);
            Map<String, Object> mappings = objectMapper.readValue(searchConfigService.getIndexMappingsJson(def), Map.class);
            synonymService.applyTo(def, settings, mappings);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("settings", settings);
            body.put("mappings", mappings);
            String createJson = objectMapper.writeValueAsString(body);

            if (client.indices().exists(e -> e.index(index)).value()) {
                client.indices().delete(d -> d.index(index));
            }
            client.indices().create(c -> c.index(index).withJson(new StringReader(createJson)));

            AtomicLong indexed = new AtomicLong();
            source.forEachBatch(def, CHUNK_SIZE, docs -> {
                applyChanges(index, docs, List.of());
                indexed.addAndGet(docs.size());
            });

            client.indices().refresh(r -> r.index(index));
            long tookMs = System.currentTimeMillis() - start;
            log.info("[{}] 전체 색인 완료: {}건, {}ms", def.name(), indexed.get(), tookMs);
            syncStateService.record(def.name(), "FULL", true, indexed.get(), "전체 색인 완료", cursor);
            return new IndexResult(indexed.get(), tookMs);
        } catch (AdminException e) {
            syncStateService.record(def.name(), "FULL", false, 0, e.getMessage(), null);
            throw e;
        } catch (Exception e) {
            log.warn("[{}] 전체 색인 실패: {}", def.name(), e.getMessage());
            syncStateService.record(def.name(), "FULL", false, 0, e.getMessage(), null);
            throw new AdminException(HttpStatus.BAD_GATEWAY, "색인에 실패했습니다: " + e.getMessage());
        } finally {
            syncStateService.unlock(def.name());
        }
    }

    /** 문서 추가/수정(upserts)과 삭제(deletes)를 bulk로 반영한다. 문서 Map의 "id"가 ES _id가 된다. */
    public void applyChanges(String index, List<Map<String, Object>> upserts, List<String> deletes) {
        List<BulkOperation> ops = new ArrayList<>(upserts.size() + deletes.size());
        for (Map<String, Object> doc : upserts) {
            Map<String, Object> copy = new LinkedHashMap<>(doc);
            String id = String.valueOf(copy.remove("id"));
            ops.add(BulkOperation.of(o -> o.index(i -> i.index(index).id(id).document(copy))));
        }
        for (String id : deletes) {
            ops.add(BulkOperation.of(o -> o.delete(d -> d.index(index).id(id))));
        }
        if (ops.isEmpty()) {
            return;
        }
        try {
            var response = client.bulk(b -> b.operations(ops));
            if (response.errors()) {
                String reason = response.items().stream().filter(i -> i.error() != null)
                        .map(i -> i.error().reason()).findFirst().orElse("알 수 없는 오류");
                throw new AdminException(HttpStatus.BAD_GATEWAY, "일부 문서 색인에 실패했습니다: " + reason);
            }
        } catch (java.io.IOException e) {
            throw new AdminException(HttpStatus.BAD_GATEWAY, "색인 요청에 실패했습니다: " + e.getMessage());
        }
    }

    public boolean indexExists(IndexDefinition def) {
        try {
            return client.indices().exists(e -> e.index(def.esIndex())).value();
        } catch (Exception e) {
            return false;
        }
    }

    public void refresh(IndexDefinition def) {
        try {
            client.indices().refresh(r -> r.index(def.esIndex()));
        } catch (Exception e) {
            log.warn("refresh 실패: {}", e.getMessage());
        }
    }
}
