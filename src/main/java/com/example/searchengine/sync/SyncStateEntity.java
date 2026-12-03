package com.example.searchengine.sync;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 인덱스별 동기화 상태. cursor는 소스의 마지막 변경 기준값(예: 변경 시각 최대값). */
@Entity
@Table(name = "sync_state")
@Getter
@NoArgsConstructor
public class SyncStateEntity {

    @Id
    @Column(length = 100)
    private String indexName;

    @Column(length = 100)
    private String cursorValue;

    private LocalDateTime lastRunAt;

    @Column(length = 20)
    private String lastMode;

    private long lastCount;

    @Column(length = 500)
    private String lastMessage;

    private boolean lastOk;

    public SyncStateEntity(String indexName) {
        this.indexName = indexName;
    }

    public void record(String mode, boolean ok, long count, String message, String newCursor) {
        this.lastRunAt = LocalDateTime.now();
        this.lastMode = mode;
        this.lastOk = ok;
        this.lastCount = count;
        this.lastMessage = message == null ? null : (message.length() > 480 ? message.substring(0, 480) : message);
        if (newCursor != null) {
            this.cursorValue = newCursor;
        }
    }
}
