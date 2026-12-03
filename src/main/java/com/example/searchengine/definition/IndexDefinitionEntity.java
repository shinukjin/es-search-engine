package com.example.searchengine.definition;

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
@Table(name = "index_definition")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IndexDefinitionEntity {

    @Id
    @Column(length = 100)
    private String name;

    @Column(nullable = false, length = 1_000_000) // DB별 큰 문자열 타입으로 매핑
    private String definitionJson;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public IndexDefinitionEntity(String name, String definitionJson) {
        this.name = name;
        this.definitionJson = definitionJson;
    }

    public void update(String definitionJson) {
        this.definitionJson = definitionJson;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }
}
