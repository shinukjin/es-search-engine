package com.example.searchengine.apikey;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "API Keys", description = "클라이언트별 검색 API 키 관리")
@RestController
@RequestMapping("/api/admin/api-keys")
@RequiredArgsConstructor
public class ApiKeyController {

    private final ApiKeyService service;

    public record KeyRequest(String name, Boolean enabled, List<String> allowedIndexes, LocalDate expiresOn) {
    }

    public record RequiredSetting(boolean required, long activeKeys) {
    }

    public record RequiredRequest(Boolean required) {
    }

    @Operation(summary = "API 키 목록", description = "키 원문은 반환하지 않습니다.")
    @GetMapping
    public List<ApiKeyService.ApiKeyView> list() {
        return service.list();
    }

    @Operation(summary = "API 키 발급", description = "응답의 apiKey 원문은 이 응답에서만 확인할 수 있습니다. allowedIndexes가 비면 모든 인덱스를 허용합니다.")
    @PostMapping
    public ApiKeyService.CreatedKey create(@RequestBody KeyRequest body) {
        return service.create(body.name(), body.allowedIndexes(), body.expiresOn());
    }

    @Operation(summary = "API 키 수정", description = "이름, 사용 여부, 허용 인덱스, 만료일을 수정합니다.")
    @PutMapping("/{id}")
    public ApiKeyService.ApiKeyView update(@PathVariable Long id, @RequestBody KeyRequest body) {
        return service.update(id, body.name(), body.enabled() == null || body.enabled(), body.allowedIndexes(), body.expiresOn());
    }

    @Operation(summary = "API 키 삭제", description = "삭제하면 즉시 사용할 수 없습니다.")
    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @Operation(summary = "검색 API 키 필수 여부 조회")
    @GetMapping("/settings")
    public RequiredSetting getSetting() {
        return new RequiredSetting(service.isRequired(), service.list().stream().filter(ApiKeyService.ApiKeyView::enabled).count());
    }

    @Operation(summary = "검색 API 키 필수 여부 변경",
            description = "켜면 /api/search*, /api/indexes/** 요청에 X-API-Key(또는 Authorization: Bearer) 헤더가 필요합니다. 활성 키가 없으면 켤 수 없습니다.")
    @PutMapping("/settings")
    public RequiredSetting setSetting(@RequestBody RequiredRequest body) {
        boolean value = service.setRequired(Boolean.TRUE.equals(body.required()));
        return new RequiredSetting(value, service.list().stream().filter(ApiKeyService.ApiKeyView::enabled).count());
    }
}
