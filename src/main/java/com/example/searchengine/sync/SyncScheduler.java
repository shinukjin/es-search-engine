package com.example.searchengine.sync;

import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.definition.IndexDefinitionService;
import com.example.searchengine.source.SourceRegistry;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 정의의 소스 옵션 syncIntervalSeconds(초, 0 또는 생략 = 수동)에 따라 증분 동기화를 주기 실행한다.
 * 실패해도 상태에 시각이 기록되어 다음 주기까지 재시도하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncScheduler {

    private static final long MIN_INTERVAL_SECONDS = 10;

    private final IndexDefinitionService definitionService;
    private final SourceRegistry sourceRegistry;
    private final SyncStateService stateService;
    private final IncrementalSyncService syncService;

    @Scheduled(fixedDelayString = "${search.sync.poll-ms:10000}", initialDelayString = "${search.sync.poll-ms:10000}")
    public void tick() {
        try {
            for (IndexDefinition def : definitionService.list()) {
                long interval = intervalSeconds(def);
                if (interval <= 0 || !sourceRegistry.get(def.sourceType()).supportsIncremental(def)) {
                    continue;
                }
                LocalDateTime last = stateService.lastRunAt(def.name());
                if (stateService.cursor(def.name()) == null
                        || (last != null && Duration.between(last, LocalDateTime.now()).getSeconds() < interval)) {
                    continue;
                }
                try {
                    syncService.run(def);
                } catch (Exception e) {
                    log.warn("[{}] 주기 동기화 실패: {}", def.name(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("동기화 스케줄러 오류: {}", e.getMessage());
        }
    }

    private static long intervalSeconds(IndexDefinition def) {
        String v = def.sourceOptions() == null ? null : def.sourceOptions().get("syncIntervalSeconds");
        if (v == null || v.isBlank()) {
            return 0;
        }
        try {
            long n = Long.parseLong(v.trim());
            return n <= 0 ? 0 : Math.max(n, MIN_INTERVAL_SECONDS);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
