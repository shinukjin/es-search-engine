package com.example.searchengine.searchlog;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.stereotype.Service;

/** search_logs 인덱스 생성/건수 조회. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SearchLogIndexService {

    private final ElasticsearchOperations elasticsearchOperations;
    private final ElasticsearchClient client;

    public void ensureIndex() {
        IndexOperations ops = elasticsearchOperations.indexOps(SearchLogDocument.class);
        if (!ops.exists()) {
            ops.createWithMapping();
            log.info("{} 인덱스 생성 완료", SearchLogDocument.INDEX_NAME);
        }
    }

    public boolean exists() {
        try {
            return client.indices().exists(e -> e.index(SearchLogDocument.INDEX_NAME)).value();
        } catch (Exception e) {
            return false;
        }
    }

    public long count() {
        try {
            if (!exists()) {
                return 0;
            }
            return client.count(c -> c.index(SearchLogDocument.INDEX_NAME)).count();
        } catch (Exception e) {
            log.warn("search_logs 건수 조회 실패: {}", e.getMessage());
            return 0;
        }
    }
}
