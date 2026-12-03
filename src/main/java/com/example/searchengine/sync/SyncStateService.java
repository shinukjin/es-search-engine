package com.example.searchengine.sync;

import com.example.searchengine.admin.AdminException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 동기화 상태 저장과 인덱스별 실행 잠금(전체 색인/증분이 동시에 돌지 않게 한다). */
@Service
@RequiredArgsConstructor
public class SyncStateService {

    private final SyncStateRepository repository;
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    @Schema(description = "동기화 상태")
    public record SyncStatus(String indexName, String cursor, LocalDateTime lastRunAt, String lastMode,
                             long lastCount, boolean lastOk, String lastMessage, boolean running) {
    }

    public SyncStatus status(String indexName) {
        SyncStateEntity e = repository.findById(indexName).orElse(null);
        boolean run = running.contains(indexName);
        if (e == null) {
            return new SyncStatus(indexName, null, null, null, 0, false, null, run);
        }
        return new SyncStatus(indexName, e.getCursorValue(), e.getLastRunAt(), e.getLastMode(), e.getLastCount(),
                e.isLastOk(), e.getLastMessage(), run);
    }

    public String cursor(String indexName) {
        return repository.findById(indexName).map(SyncStateEntity::getCursorValue).orElse(null);
    }

    public LocalDateTime lastRunAt(String indexName) {
        return repository.findById(indexName).map(SyncStateEntity::getLastRunAt).orElse(null);
    }

    /** 이미 실행 중이면 409. 반드시 finally에서 unlock 한다. */
    public void lock(String indexName) {
        if (!running.add(indexName)) {
            throw new AdminException(HttpStatus.CONFLICT, "'" + indexName + "' 색인/동기화가 이미 실행 중입니다.");
        }
    }

    public boolean tryLock(String indexName) {
        return running.add(indexName);
    }

    public void unlock(String indexName) {
        running.remove(indexName);
    }

    @Transactional
    public void record(String indexName, String mode, boolean ok, long count, String message, String newCursor) {
        SyncStateEntity e = repository.findById(indexName).orElseGet(() -> new SyncStateEntity(indexName));
        e.record(mode, ok, count, message, newCursor);
        repository.save(e);
    }

    @Transactional
    public void delete(String indexName) {
        repository.deleteById(indexName);
    }
}
