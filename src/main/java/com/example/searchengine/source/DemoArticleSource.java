package com.example.searchengine.source;

import com.example.searchengine.definition.IndexDefinition;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/** 다중 인덱스 검증용 데모 소스: 코드 없이 정의만으로 다른 도메인이 검색되는지 확인한다. */
@Component
public class DemoArticleSource implements SourceConnector {

    private static final int TOTAL = 300;
    private static final String[] TOPICS = {"검색엔진", "형태소 분석", "자동완성", "색인 설계", "랭킹 튜닝", "로그 분석", "한국어 처리", "클러스터 운영"};
    private static final String[] KINDS = {"입문 가이드", "실전 노하우", "장애 사례", "성능 개선기", "설계 원칙", "자주 묻는 질문"};
    private static final String[] AUTHORS = {"김서연", "이도윤", "박지후", "최하은", "정우진", "한지민"};
    private static final String[] TAGS = {"가이드", "운영", "개발", "분석"};

    @Override
    public String type() {
        return "demo-articles";
    }

    @Override
    public long count(IndexDefinition def) {
        return TOTAL;
    }

    @Override
    public void forEachBatch(IndexDefinition def, int batchSize, Consumer<List<Map<String, Object>>> sink) {
        List<Map<String, Object>> batch = new ArrayList<>();
        for (int i = 0; i < TOTAL; i++) {
            String topic = TOPICS[i % TOPICS.length];
            String kind = KINDS[(i / 3) % KINDS.length];
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", "A" + (1000 + i));
            m.put("title", topic + " " + kind + " #" + (i + 1));
            m.put("body", topic + "를 처음 다루는 팀을 위해 " + kind + " 형태로 정리했습니다. 실제 운영에서 겪은 문제와 해결 과정을 함께 담았습니다.");
            m.put("author", AUTHORS[i % AUTHORS.length]);
            m.put("tag", TAGS[(i / 2) % TAGS.length]);
            m.put("views", 100L + (i * 37L) % 5000);
            m.put("publishedAt", LocalDate.of(2026, 1, 1).plusDays(i % 330).toString());
            batch.add(m);
            if (batch.size() >= batchSize) {
                sink.accept(batch);
                batch = new ArrayList<>();
            }
        }
        if (!batch.isEmpty()) {
            sink.accept(batch);
        }
    }
}
