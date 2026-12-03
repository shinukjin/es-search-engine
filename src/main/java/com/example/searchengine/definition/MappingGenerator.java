package com.example.searchengine.definition;

import java.util.LinkedHashMap;
import java.util.Map;

/** 인덱스 정의에서 ES mappings를 만든다. */
public final class MappingGenerator {

    private MappingGenerator() {
    }

    public static Map<String, Object> mappings(IndexDefinition def) {
        Map<String, Object> props = new LinkedHashMap<>();
        for (FieldDef f : def.fields()) {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("type", f.type());
            if ("text".equals(f.type())) {
                p.put("analyzer", f.analyzer() == null || f.analyzer().isBlank() ? "korean" : f.analyzer());
                Map<String, Object> sub = new LinkedHashMap<>();
                if (f.autocomplete()) {
                    Map<String, Object> ac = new LinkedHashMap<>();
                    ac.put("type", "text");
                    ac.put("analyzer", "autocomplete_index");
                    ac.put("search_analyzer", "autocomplete_search");
                    sub.put("autocomplete", ac);
                }
                if (f.keyword()) {
                    sub.put("keyword", Map.of("type", "keyword"));
                }
                if (!sub.isEmpty()) {
                    p.put("fields", sub);
                }
            }
            props.put(f.name(), p);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("properties", props);
        return root;
    }
}
