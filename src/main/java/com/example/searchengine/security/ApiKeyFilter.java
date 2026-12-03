package com.example.searchengine.security;

import com.example.searchengine.apikey.ApiKeyEntity;
import com.example.searchengine.apikey.ApiKeyService;
import com.example.searchengine.definition.IndexDefinitionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 검색 API(/api/search*, /api/indexes/**)의 클라이언트 API 키 검사.
 * 관리 화면에서 '키 필수'를 켠 경우에만 동작하고, 꺼져 있으면(기본) 공개다.
 * 키는 X-API-Key 헤더 또는 Authorization: Bearer 로 전달한다.
 */
@Component
@RequiredArgsConstructor
public class ApiKeyFilter extends OncePerRequestFilter {

    private static final Pattern INDEX_PATH = Pattern.compile("^/api/indexes/([^/]+)(/.*)?$");

    private final ApiKeyService apiKeyService;
    private final IndexDefinitionService definitionService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        boolean target = uri.equals("/api/search") || uri.startsWith("/api/search/")
                || uri.equals("/api/indexes") || uri.startsWith("/api/indexes/");
        return !target || "OPTIONS".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!apiKeyService.isRequired()) {
            chain.doFilter(request, response);
            return;
        }
        Optional<ApiKeyEntity> key = apiKeyService.verify(extract(request));
        if (key.isEmpty()) {
            response.setHeader("WWW-Authenticate", "Bearer realm=\"search-api\"");
            AdminAuthFilter.json(response, 401, "유효한 API 키가 필요합니다 (X-API-Key 헤더).");
            return;
        }
        String index = targetIndex(request.getRequestURI());
        if (index != null && !ApiKeyService.allows(key.get(), index)) {
            AdminAuthFilter.json(response, 403, "이 API 키는 '" + index + "' 인덱스를 사용할 수 없습니다.");
            return;
        }
        chain.doFilter(request, response);
    }

    private static String extract(HttpServletRequest request) {
        String h = request.getHeader("X-API-Key");
        if (h != null && !h.isBlank()) {
            return h;
        }
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return auth.substring(7);
        }
        return null;
    }

    /** 요청이 향하는 인덱스 이름. 목록(/api/indexes)은 null(키만 확인), 호환 경로는 기본 인덱스. */
    private String targetIndex(String uri) {
        Matcher m = INDEX_PATH.matcher(uri);
        if (m.matches()) {
            return m.group(1);
        }
        if (uri.equals("/api/indexes")) {
            return null;
        }
        try {
            return definitionService.getDefault().name();
        } catch (Exception e) {
            return null;
        }
    }
}
