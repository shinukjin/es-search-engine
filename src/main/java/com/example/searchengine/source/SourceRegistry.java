package com.example.searchengine.source;

import com.example.searchengine.admin.AdminException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SourceRegistry {

    private final Map<String, SourceConnector> byType = new LinkedHashMap<>();

    public SourceRegistry(List<SourceConnector> connectors) {
        connectors.forEach(c -> byType.put(c.type(), c));
    }

    public SourceConnector get(String type) {
        SourceConnector c = byType.get(type);
        if (c == null) {
            throw new AdminException(HttpStatus.BAD_REQUEST,
                    "지원하지 않는 데이터 소스입니다: " + type + " (사용 가능: " + String.join(", ", byType.keySet()) + ")");
        }
        return c;
    }

    public List<String> types() {
        return List.copyOf(byType.keySet());
    }
}
