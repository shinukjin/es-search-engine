package com.example.searchengine.sync;

import com.example.searchengine.admin.AdminException;
import com.example.searchengine.definition.IndexDefinition;
import com.example.searchengine.index.IndexService;
import com.example.searchengine.source.SourceConnector;
import com.example.searchengine.source.SourceRegistry;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 변경 시각 기준 증분 동기화. 삭제는 소스의 deletedColumn(소프트 삭제)으로만 감지한다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class IncrementalSyncService {

    private static final int BATCH = 500;

    private final SourceRegistry sourceRegistry;
    private final IndexService indexService;
    private final SyncStateService stateService;

    @Schema(description = "증분 동기화 결과")
    public record SyncResult(long upserted, long deleted, long tookMs, String cursor) {
    }

    public SyncResult run(IndexDefinition def) {
        SourceConnector source = sourceRegistry.get(def.sourceType());
        if (!source.supportsIncremental(def)) {
            throw new AdminException(HttpStatus.BAD_REQUEST,
                    "증분 동기화를 하려면 소스 옵션 'updatedColumn'(변경 시각 컬럼)이 필요합니다. (소스: " + def.sourceType() + ")");
        }
        stateService.lock(def.name());
        long start = System.currentTimeMillis();
        try {
            String cursor = stateService.cursor(def.name());
            if (cursor == null || !indexService.indexExists(def)) {
                throw new AdminException(HttpStatus.CONFLICT, "기준값이 없습니다. 먼저 전체 색인을 한 번 실행하세요.");
            }
            AtomicLong up = new AtomicLong();
            AtomicLong del = new AtomicLong();
            String next = source.forEachChange(def, cursor, BATCH, batch -> {
                indexService.applyChanges(def.esIndex(), batch.upserts(), batch.deletes());
                up.addAndGet(batch.upserts().size());
                del.addAndGet(batch.deletes().size());
            });
            if (up.get() + del.get() > 0) {
                indexService.refresh(def);
            }
            long took = System.currentTimeMillis() - start;
            stateService.record(def.name(), "INCREMENTAL", true, up.get() + del.get(),
                    "수정 " + up.get() + "건, 삭제 " + del.get() + "건", next);
            log.info("[{}] 증분 동기화: 수정 {}건, 삭제 {}건, {}ms", def.name(), up.get(), del.get(), took);
            return new SyncResult(up.get(), del.get(), took, next);
        } catch (AdminException e) {
            stateService.record(def.name(), "INCREMENTAL", false, 0, e.getMessage(), null);
            throw e;
        } catch (Exception e) {
            stateService.record(def.name(), "INCREMENTAL", false, 0, e.getMessage(), null);
            throw new AdminException(HttpStatus.BAD_GATEWAY, "증분 동기화에 실패했습니다: " + e.getMessage());
        } finally {
            stateService.unlock(def.name());
        }
    }
}
