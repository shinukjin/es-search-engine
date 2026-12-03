package com.example.searchengine.searchlog;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.stereotype.Component;

/** search_logs 건수가 TOTAL 미만이면 분석용 더미 로그를 ES에만 채운다. */
@Slf4j
@Component
@org.springframework.context.annotation.Profile("demo")
@Order(100)
@RequiredArgsConstructor
public class SampleSearchLogLoader implements ApplicationRunner {

    private static final int TOTAL = 100_000;
    private static final int BATCH_SIZE = 2000;
    private static final int DAYS = 30;

    private static final List<WeightedKeyword> KEYWORDS = List.of(
            w("무선", 12, 50, 300),
            w("이어폰", 10, 30, 250),
            w("삼성", 9, 40, 200),
            w("노트북", 8, 20, 180),
            w("에어프라이어", 6, 10, 150),
            w("청소기", 5, 15, 120),
            w("나이키", 5, 20, 100),
            w("키보드", 4, 10, 80),
            w("가습기", 3, 5, 60),
            w("선풍기", 3, 5, 50),
            w("zzqq", 4, 0, 0),
            w("없는상품xyz", 3, 0, 0),
            w("asdfgh", 2, 0, 0),
            w("쿼티", 2, 0, 0),
            w("미니", 3, 5, 40),
            w("프로", 3, 5, 40),
            w("애플", 4, 10, 90),
            w("샤오미", 3, 8, 70),
            w("쿠쿠", 3, 8, 70),
            w("캠핑", 2, 5, 40));

    private final SearchLogIndexService searchLogIndexService;
    private final ElasticsearchOperations elasticsearchOperations;

    @Override
    public void run(ApplicationArguments args) {
        try {
            searchLogIndexService.ensureIndex();
            long existing = searchLogIndexService.count();
            if (existing >= TOTAL) {
                return;
            }
            log.info("search_logs 시드 시작 (현재 {}건 → {}건)", existing, TOTAL);

            Random random = new Random(42);
            int[] weights = KEYWORDS.stream().mapToInt(WeightedKeyword::weight).toArray();
            int weightSum = 0;
            for (int w : weights) {
                weightSum += w;
            }

            List<SearchLogDocument> batch = new ArrayList<>(BATCH_SIZE);
            int target = TOTAL - (int) existing;
            for (int i = 0; i < target; i++) {
                WeightedKeyword pick = pick(random, weightSum);
                long resultCount = pick.maxResult() == 0
                        ? 0
                        : pick.minResult() + random.nextInt(Math.max(1, pick.maxResult() - pick.minResult() + 1));
                Instant at = Instant.now()
                        .minus(random.nextInt(DAYS), ChronoUnit.DAYS)
                        .minus(random.nextInt(24), ChronoUnit.HOURS)
                        .minus(random.nextInt(60), ChronoUnit.MINUTES);

                batch.add(SearchLogDocument.builder()
                        .id(UUID.randomUUID().toString())
                        .keyword(pick.keyword())
                        .resultCount(resultCount)
                        .searchedAt(at)
                        .zeroResult(resultCount == 0)
                        .build());

                if (batch.size() >= BATCH_SIZE) {
                    elasticsearchOperations.save(batch);
                    existing += batch.size();
                    log.info("search_logs 배치 저장: {}/{}", existing, TOTAL);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                elasticsearchOperations.save(batch);
                existing += batch.size();
                log.info("search_logs 배치 저장: {}/{}", existing, TOTAL);
            }
            elasticsearchOperations.indexOps(SearchLogDocument.class).refresh();
            log.info("search_logs 샘플 {}건 시드 완료", searchLogIndexService.count());
        } catch (Exception e) {
            log.warn("search_logs 시드 실패: {}", e.getMessage());
        }
    }

    private WeightedKeyword pick(Random random, int weightSum) {
        int r = random.nextInt(weightSum);
        int acc = 0;
        for (WeightedKeyword k : KEYWORDS) {
            acc += k.weight();
            if (r < acc) {
                return k;
            }
        }
        return KEYWORDS.get(KEYWORDS.size() - 1);
    }

    private static WeightedKeyword w(String keyword, int weight, int minResult, int maxResult) {
        return new WeightedKeyword(keyword, weight, minResult, maxResult);
    }

    private record WeightedKeyword(String keyword, int weight, int minResult, int maxResult) {
    }
}
