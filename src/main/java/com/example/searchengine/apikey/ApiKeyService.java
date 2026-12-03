package com.example.searchengine.apikey;

import com.example.searchengine.admin.AdminException;
import com.example.searchengine.config.SearchConfigEntity;
import com.example.searchengine.config.SearchConfigRepository;
import com.example.searchengine.definition.IndexDefinitionService;
import io.swagger.v3.oas.annotations.media.Schema;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApiKeyService {

    public static final String KEY_REQUIRED = "search_api_key_required";
    private static final String PREFIX = "sk_";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ApiKeyRepository repository;
    private final SearchConfigRepository configRepository;
    private final IndexDefinitionService definitionService;

    @Schema(description = "API 키 (원문 제외)")
    public record ApiKeyView(Long id, String name, String keyPrefix, boolean enabled, List<String> allowedIndexes,
                             LocalDateTime createdAt, LocalDateTime lastUsedAt, LocalDate expiresOn, boolean expired) {
    }

    @Schema(description = "API 키 발급 결과. apiKey 원문은 이때만 확인할 수 있다.")
    public record CreatedKey(ApiKeyView key, String apiKey) {
    }

    // ---------- 설정: 검색 API 키 필수 여부 ----------

    public boolean isRequired() {
        return configRepository.findById(KEY_REQUIRED).map(e -> "true".equals(e.getConfigValue())).orElse(false);
    }

    @Transactional
    public boolean setRequired(boolean required) {
        if (required && repository.countByEnabledTrue() == 0) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "사용 가능한 API 키가 없습니다. 키를 먼저 발급한 뒤 켜세요.");
        }
        SearchConfigEntity e = configRepository.findById(KEY_REQUIRED).orElseGet(() -> new SearchConfigEntity(KEY_REQUIRED, "false"));
        e.updateValue(String.valueOf(required));
        configRepository.save(e);
        return required;
    }

    // ---------- 관리 ----------

    public List<ApiKeyView> list() {
        return repository.findAll().stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(this::view).toList();
    }

    @Transactional
    public CreatedKey create(String name, List<String> allowedIndexes, LocalDate expiresOn) {
        String cleanName = cleanName(name);
        String allowed = cleanIndexes(allowedIndexes);
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String plain = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        ApiKeyEntity saved = repository.save(new ApiKeyEntity(hash(plain), plain.substring(0, PREFIX.length() + 8),
                cleanName, allowed, expiresOn));
        return new CreatedKey(view(saved), plain);
    }

    @Transactional
    public ApiKeyView update(Long id, String name, boolean enabled, List<String> allowedIndexes, LocalDate expiresOn) {
        ApiKeyEntity e = repository.findById(id)
                .orElseThrow(() -> new AdminException(HttpStatus.NOT_FOUND, "API 키를 찾을 수 없습니다."));
        e.update(cleanName(name), enabled, cleanIndexes(allowedIndexes), expiresOn);
        if (!enabled && isRequired() && repository.countByEnabledTrue() <= 0) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "API 키 필수가 켜져 있어 마지막 활성 키를 끌 수 없습니다. 먼저 '키 필수'를 끄세요.");
        }
        return view(repository.save(e));
    }

    @Transactional
    public void delete(Long id) {
        ApiKeyEntity e = repository.findById(id)
                .orElseThrow(() -> new AdminException(HttpStatus.NOT_FOUND, "API 키를 찾을 수 없습니다."));
        repository.delete(e);
        if (isRequired() && repository.countByEnabledTrue() == 0) {
            setRequired(false); // 키가 하나도 없으면 잠기지 않도록 자동으로 해제
        }
    }

    // ---------- 검증 (검색 요청 경로) ----------

    /** 유효한(켜져 있고 만료되지 않은) 키면 반환한다. 마지막 사용 시각은 1분에 한 번만 갱신한다. */
    public Optional<ApiKeyEntity> verify(String plain) {
        if (plain == null || plain.isBlank()) {
            return Optional.empty();
        }
        Optional<ApiKeyEntity> found = repository.findByKeyHash(hash(plain.trim()));
        found = found.filter(ApiKeyEntity::isEnabled)
                .filter(k -> k.getExpiresOn() == null || !LocalDate.now().isAfter(k.getExpiresOn()));
        found.ifPresent(k -> {
            if (k.getLastUsedAt() == null || Duration.between(k.getLastUsedAt(), LocalDateTime.now()).toSeconds() >= 60) {
                k.touch();
                repository.save(k);
            }
        });
        return found;
    }

    public static boolean allows(ApiKeyEntity key, String indexName) {
        String allowed = key.getAllowedIndexes();
        if (allowed == null || allowed.isBlank()) {
            return true;
        }
        return Arrays.asList(allowed.split(",")).contains(indexName);
    }

    // ---------- 내부 ----------

    private String cleanName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || n.length() > 100) {
            throw new AdminException(HttpStatus.BAD_REQUEST, "키 이름은 1~100자로 입력하세요 (예: 쇼핑몰 웹).");
        }
        return n;
    }

    private String cleanIndexes(List<String> names) {
        if (names == null || names.isEmpty()) {
            return null;
        }
        for (String n : names) {
            definitionService.get(n); // 없는 인덱스면 404
        }
        return String.join(",", names);
    }

    private ApiKeyView view(ApiKeyEntity e) {
        List<String> idx = e.getAllowedIndexes() == null || e.getAllowedIndexes().isBlank()
                ? List.of() : Arrays.asList(e.getAllowedIndexes().split(","));
        boolean expired = e.getExpiresOn() != null && LocalDate.now().isAfter(e.getExpiresOn());
        return new ApiKeyView(e.getId(), e.getName(), e.getKeyPrefix(), e.isEnabled(), idx, e.getCreatedAt(),
                e.getLastUsedAt(), e.getExpiresOn(), expired);
    }

    static String hash(String plain) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(plain.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
