package com.example.searchengine.config;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "search_config")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SearchConfigEntity {

    @Id
    @Column(length = 100)
    private String configKey;

    @Column(nullable = false, length = 1_000_000) // DB별 큰 문자열 타입으로 매핑 (MSSQL nvarchar(max), MySQL mediumtext 등)
    private String configValue;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public SearchConfigEntity(String configKey, String configValue) {
        this.configKey = configKey;
        this.configValue = configValue;
    }

    public void updateValue(String configValue) {
        this.configValue = configValue;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }
}
