package com.example.searchengine.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 다른 사이트에서 검색 API를 브라우저로 호출(임베드 위젯 등)할 수 있게 허용할 출처 목록.
 * 기본은 비어 있어 허용하지 않는다. 검색 API(GET)만 열고 관리 API는 열지 않는다.
 * 설정: search.cors.allowed-origins (환경변수 SEARCH_CORS_ALLOWED_ORIGINS, 쉼표 구분, 예: https://shop.example.com)
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] origins;

    public CorsConfig(@Value("${search.cors.allowed-origins:}") String allowed) {
        this.origins = java.util.Arrays.stream(allowed.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (origins.length == 0) {
            return;
        }
        for (String path : new String[] {"/api/search/**", "/api/indexes", "/api/indexes/**"}) {
            registry.addMapping(path)
                    .allowedOrigins(origins)
                    .allowedMethods("GET", "OPTIONS")
                    .allowedHeaders("X-API-Key", "Authorization", "Content-Type")
                    .maxAge(3600);
        }
    }
}
