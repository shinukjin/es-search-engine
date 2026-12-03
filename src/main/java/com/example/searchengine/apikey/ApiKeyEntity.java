package com.example.searchengine.apikey;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 클라이언트용 검색 API 키. 키 원문은 저장하지 않고 SHA-256 해시만 저장한다. */
@Entity
@Table(name = "api_key")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApiKeyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String keyHash;

    /** 화면 식별용 앞부분 (예: sk_ab12cd34). */
    @Column(nullable = false, length = 20)
    private String keyPrefix;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private boolean enabled = true;

    /** 쉼표로 구분한 허용 인덱스 이름. 비어 있으면 모든 인덱스. */
    @Column(length = 1000)
    private String allowedIndexes;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime lastUsedAt;

    /** 이 날짜(포함)까지 사용 가능. null이면 무기한. */
    private LocalDate expiresOn;

    public ApiKeyEntity(String keyHash, String keyPrefix, String name, String allowedIndexes, LocalDate expiresOn) {
        this.keyHash = keyHash;
        this.keyPrefix = keyPrefix;
        this.name = name;
        this.allowedIndexes = allowedIndexes;
        this.expiresOn = expiresOn;
        this.enabled = true;
        this.createdAt = LocalDateTime.now();
    }

    public void update(String name, boolean enabled, String allowedIndexes, LocalDate expiresOn) {
        this.name = name;
        this.enabled = enabled;
        this.allowedIndexes = allowedIndexes;
        this.expiresOn = expiresOn;
    }

    public void touch() {
        this.lastUsedAt = LocalDateTime.now();
    }
}
