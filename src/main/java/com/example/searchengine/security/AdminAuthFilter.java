package com.example.searchengine.security;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 관리 화면(/admin/**)과 관리 API(/api/admin/**) 보호.
 * - 브라우저: HTTP Basic (search.admin.username / search.admin.password)
 * - 스크립트: X-Admin-Key 헤더 (search.admin.api-key)
 * 비밀번호를 설정하지 않으면: demo 프로파일은 인증 없음, 그 외에는 기동 때마다 임시 비밀번호를 만들어 로그에 출력한다.
 * Basic 인증으로 상태를 바꾸는 요청(POST/PUT/DELETE)은 CSRF 방어를 위해 X-Requested-With 헤더를 요구한다.
 */
@Slf4j
@Component
public class AdminAuthFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final Environment environment;

    @Value("${search.admin.username:admin}")
    private String username;
    @Value("${search.admin.password:}")
    private String password;
    @Value("${search.admin.api-key:}")
    private String adminKey;

    private boolean enabled = true;

    public AdminAuthFilter(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    void init() {
        if (password == null || password.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("demo"))) {
                enabled = false;
                log.warn("관리자 인증이 꺼져 있습니다 (demo 프로파일, search.admin.password 미설정). 운영에서 사용하지 마세요.");
            } else {
                byte[] raw = new byte[15];
                new SecureRandom().nextBytes(raw);
                password = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
                log.warn("search.admin.password 가 설정되지 않아 임시 관리자 계정을 만들었습니다. 사용자: {} / 비밀번호: {} (재기동하면 바뀝니다)",
                        username, password);
            }
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !(uri.equals("/admin") || uri.startsWith("/admin/") || uri.startsWith("/api/admin/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!enabled) {
            chain.doFilter(request, response);
            return;
        }
        String key = request.getHeader("X-Admin-Key");
        if (key != null && !adminKey.isBlank() && same(key, adminKey)) {
            chain.doFilter(request, response);
            return;
        }
        if (basicValid(request.getHeader("Authorization"))) {
            if (!SAFE_METHODS.contains(request.getMethod()) && request.getHeader("X-Requested-With") == null) {
                json(response, 403, "잘못된 요청입니다 (X-Requested-With 헤더가 필요합니다).");
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        response.setHeader("WWW-Authenticate", "Basic realm=\"search-admin\", charset=\"UTF-8\"");
        json(response, 401, "관리자 인증이 필요합니다.");
    }

    private boolean basicValid(String header) {
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return false;
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
            int i = decoded.indexOf(':');
            if (i < 0) {
                return false;
            }
            boolean u = same(decoded.substring(0, i), username);
            boolean p = same(decoded.substring(i + 1), password);
            return u && p;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    static void json(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\":\"" + message.replace("\"", "'") + "\"}");
    }
}
