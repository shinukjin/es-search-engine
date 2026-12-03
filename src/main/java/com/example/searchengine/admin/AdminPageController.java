package com.example.searchengine.admin;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 관리 화면 페이지 라우팅. 화면이 추가될 때마다 매핑을 늘린다. */
@Controller
public class AdminPageController {

    @GetMapping("/admin")
    public String dashboard() {
        return "admin/dashboard";
    }

    @GetMapping("/admin/analyzer")
    public String analyzer() {
        return "admin/analyzer";
    }

    @GetMapping("/admin/mapping")
    public String mapping() {
        return "admin/mapping";
    }

    @GetMapping("/admin/stats")
    public String stats() {
        return "admin/stats";
    }

    @GetMapping("/admin/logs")
    public String logs() {
        return "admin/logs";
    }

    @GetMapping("/admin/indexes")
    public String indexes() {
        return "admin/indexes";
    }

    @GetMapping("/admin/api-keys")
    public String apiKeys() {
        return "admin/api-keys";
    }

    @GetMapping("/admin/synonyms")
    public String synonyms() {
        return "admin/synonyms";
    }

    @GetMapping("/admin/debug")
    public String debug() {
        return "admin/debug";
    }
}
