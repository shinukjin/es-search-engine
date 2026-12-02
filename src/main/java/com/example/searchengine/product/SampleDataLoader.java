package com.example.searchengine.product;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** product 테이블이 비어 있을 때만 한글 더미 상품을 생성한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SampleDataLoader implements ApplicationRunner {

    private static final int TOTAL = 1000;

    private static final Map<String, List<String>> CATEGORY_ITEMS = Map.of(
            "전자기기", List.of("무선 이어폰", "블루투스 스피커", "스마트워치", "보조배터리", "노트북 거치대", "무선 충전기", "모니터"),
            "컴퓨터", List.of("기계식 키보드", "무선 마우스", "노트북", "웹캠", "외장 SSD", "USB 허브", "게이밍 헤드셋"),
            "생활가전", List.of("공기청정기", "로봇청소기", "전기포트", "에어프라이어", "선풍기", "가습기", "무선 청소기"),
            "패션", List.of("후드 티셔츠", "러닝화", "크로스백", "청바지", "경량 패딩", "운동화", "백팩"),
            "주방용품", List.of("스테인리스 텀블러", "프라이팬", "도마", "밀폐 용기", "커피 그라인더", "전기 그릴", "칼 세트"));

    private static final List<String> BRANDS = List.of(
            "삼성", "엘지", "애플", "소니", "샤오미", "나이키", "아디다스", "로지텍", "레노버", "다이슨", "쿠쿠", "필립스");

    private static final List<String> ADJECTIVES = List.of(
            "프리미엄", "초경량", "대용량", "저소음", "가성비", "고급형", "휴대용", "스마트", "무선", "미니", "올인원", "프로");

    private static final List<String> FEATURES = List.of(
            "배터리가 오래가고", "디자인이 깔끔하며", "사용법이 간단하고", "내구성이 뛰어나고",
            "소음이 적으며", "휴대하기 편리하고", "가격 대비 성능이 좋고", "선물용으로 인기가 많고");

    private static final List<String> USES = List.of(
            "집에서 사용하기 좋습니다", "사무실에서 쓰기 적합합니다", "여행 시 챙기기 좋습니다",
            "학생과 직장인 모두에게 추천합니다", "일상 어디서나 활용할 수 있습니다");

    private final ProductRepository productRepository;

    @Override
    public void run(ApplicationArguments args) {
        if (productRepository.count() > 0) {
            return;
        }
        Random random = new Random(42);
        List<String> categories = new ArrayList<>(CATEGORY_ITEMS.keySet());
        List<Product> products = new ArrayList<>(TOTAL);

        for (int i = 0; i < TOTAL; i++) {
            String category = categories.get(random.nextInt(categories.size()));
            List<String> items = CATEGORY_ITEMS.get(category);
            String item = items.get(random.nextInt(items.size()));
            String brand = BRANDS.get(random.nextInt(BRANDS.size()));
            String adjective = ADJECTIVES.get(random.nextInt(ADJECTIVES.size()));
            String model = String.valueOf((char) ('A' + random.nextInt(26))) + (100 + random.nextInt(900));

            String name = brand + " " + adjective + " " + item + " " + model;
            String description = brand + "의 " + adjective + " " + item + "입니다. "
                    + FEATURES.get(random.nextInt(FEATURES.size())) + " "
                    + USES.get(random.nextInt(USES.size())) + ".";
            long price = (1 + random.nextInt(300)) * 1000L;

            products.add(Product.builder()
                    .name(name)
                    .description(description)
                    .brand(brand)
                    .category(category)
                    .price(price)
                    .build());
        }
        productRepository.saveAll(products);
        log.info("샘플 상품 {}건 생성 완료", products.size());
    }
}
