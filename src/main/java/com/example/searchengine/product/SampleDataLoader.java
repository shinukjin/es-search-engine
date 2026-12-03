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
import org.springframework.transaction.annotation.Transactional;

/** product 건수가 TOTAL 미만이면 전체 재생성한다. */
@Slf4j
@Component
@org.springframework.context.annotation.Profile("demo")
@RequiredArgsConstructor
public class SampleDataLoader implements ApplicationRunner {

    private static final int TOTAL = 50000;
    private static final int BATCH_SIZE = 2000;

    private static final Map<String, List<String>> CATEGORY_ITEMS = Map.ofEntries(
            Map.entry("전자기기", List.of("무선 이어폰", "블루투스 스피커", "스마트워치", "보조배터리", "노트북 거치대", "무선 충전기", "모니터", "태블릿", "스마트 밴드")),
            Map.entry("컴퓨터", List.of("기계식 키보드", "무선 마우스", "노트북", "웹캠", "외장 SSD", "USB 허브", "게이밍 헤드셋", "그래픽카드", "메모리")),
            Map.entry("생활가전", List.of("공기청정기", "로봇청소기", "전기포트", "에어프라이어", "선풍기", "가습기", "무선 청소기", "제습기", "다리미")),
            Map.entry("패션", List.of("후드 티셔츠", "러닝화", "크로스백", "청바지", "경량 패딩", "운동화", "백팩", "니트", "코트")),
            Map.entry("주방용품", List.of("스테인리스 텀블러", "프라이팬", "도마", "밀폐 용기", "커피 그라인더", "전기 그릴", "칼 세트", "믹서기", "토스터")),
            Map.entry("뷰티", List.of("수분 크림", "선크림", "클렌징폼", "립스틱", "파운데이션", "세럼", "마스크팩", "아이크림", "헤어 에센스", "바디로션")),
            Map.entry("식품", List.of("유기농 쌀", "견과 믹스", "원두커피", "녹차", "단백질 바", "올리브오일", "꿀", "김치", "라면 세트", "간편식 도시락")),
            Map.entry("스포츠/레저", List.of("요가매트", "덤벨", "자전거 헬멧", "수영 고글", "테니스 라켓", "축구공", "캠핑 의자", "등산 스틱", "헬스 밴드")),
            Map.entry("도서", List.of("소설", "자기계발서", "경제 경영서", "요리책", "여행 가이드", "에세이", "아동 동화", "만화", "사전", "문제집")),
            Map.entry("가구/인테리어", List.of("책상", "의자", "옷장", "소파", "침대 프레임", "스탠드 조명", "커튼", "러그", "수납장", "거울")),
            Map.entry("유아/완구", List.of("유모차", "카시트", "젖병", "블록 세트", "인형", "퍼즐", "목욕 장난감", "아기 이불", "유아용 식기", "보드게임")),
            Map.entry("반려용품", List.of("강아지 사료", "고양이 모래", "펫 캐리어", "자동 급식기", "리드줄", "장난감 공", "펫 하우스", "빗", "간식", "네일 클리퍼")),
            Map.entry("자동차용품", List.of("블랙박스", "차량용 청소기", "방향제", "시트 커버", "내비게이션", "타이어 공기압 측정기", "점프스타터", "와이퍼", "핸드폰 거치대")),
            Map.entry("문구/오피스", List.of("볼펜 세트", "노트북 다이어리", "스테이플러", "파일 홀더", "형광펜", "가위", "풀", "화이트보드", "데스크 매트", "계산기")),
            Map.entry("건강/헬스", List.of("비타민", "프로틴 파우더", "혈압계", "체중계", "마사지건", "폼롤러", "보호대", "수면안대", "건강즙", "오메가3")),
            Map.entry("카메라/영상", List.of("미러리스 카메라", "액션캠", "삼각대", "렌즈", "카메라 가방", "LED 조명", "짐벌", "메모리카드", "렌즈필터")),
            Map.entry("음향", List.of("유선 이어폰", "스튜디오 마이크", "오디오 인터페이스", "DAC 앰프", "턴테이블", "사운드바", "홈시어터", "이어폰 케이스")),
            Map.entry("게임", List.of("콘솔 게임기", "게임 패드", "게이밍 의자", "게이밍 모니터", "VR 헤드셋", "조이스틱", "게임 타이틀", "쿨링팬")),
            Map.entry("아웃도어", List.of("텐트", "침낭", "백패킹 배낭", "캠핑 스토브", "랜턴", "아이스박스", "타프", "코펠", "등산 자켓")),
            Map.entry("신발", List.of("스니커즈", "구두", "샌들", "부츠", "슬리퍼", "등산화", "키즈 운동화", "워킹화", "로퍼")),
            Map.entry("가방/잡화", List.of("토트백", "숄더백", "지갑", "벨트", "모자", "선글라스", "스카프", "우산", "파우치", "카드지갑")),
            Map.entry("주얼리/시계", List.of("금목걸이", "은반지", "귀걸이", "팔찌", "커플링", "가죽 시계", "메탈 시계", "스마트 주얼리", "펜던트")),
            Map.entry("공구/DIY", List.of("전동드릴", "드라이버 세트", "공구함", "줄자", "해머", "톱", "접착제", "페인트 롤러", "안전장갑", "멀티탭")),
            Map.entry("계절가전", List.of("에어컨", "히터", "온풍기", "전기장판", "온수매트", "냉풍기", "보일러 매트", "써큘레이터", "온풍 히터")));

    private static final List<String> BRANDS = List.of(
            "삼성", "엘지", "애플", "소니", "샤오미", "나이키", "아디다스", "로지텍", "레노버", "다이슨",
            "쿠쿠", "필립스", "캐논", "니콘", "보스", "제이비엘", "뉴발란스", "퓨마", "노스페이스", "코오롱",
            "아모레퍼시픽", "설화수", "이니스프리", "올리브영", "네스프레소", "스타벅스", "락앤락", "한샘", "일룸",
            "카카오", "네이버", "현대", "기아", "보쉬", "디월트", "시티즌", "세이코", "구찌", "프라다", "무신사");

    private static final List<String> ADJECTIVES = List.of(
            "프리미엄", "초경량", "대용량", "저소음", "가성비", "고급형", "휴대용", "스마트", "무선", "미니",
            "올인원", "프로", "컴팩트", "친환경", "프리미엄급", "초고속", "멀티", "슬림", "방수", "신상");

    private static final List<String> FEATURES = List.of(
            "배터리가 오래가고", "디자인이 깔끔하며", "사용법이 간단하고", "내구성이 뛰어나고",
            "소음이 적으며", "휴대하기 편리하고", "가격 대비 성능이 좋고", "선물용으로 인기가 많고",
            "마감이 꼼꼼하며", "유지보수가 쉽고", "소재가 고급스럽고", "리뷰 평점이 높고");

    private static final List<String> USES = List.of(
            "집에서 사용하기 좋습니다", "사무실에서 쓰기 적합합니다", "여행 시 챙기기 좋습니다",
            "학생과 직장인 모두에게 추천합니다", "일상 어디서나 활용할 수 있습니다",
            "캠핑과 야외활동에도 잘 맞습니다", "가족 모두가 쓰기 편합니다", "선물하기에도 좋습니다");

    private final ProductRepository productRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long existing = productRepository.count();
        if (existing >= TOTAL) {
            return;
        }
        if (existing > 0) {
            productRepository.deleteAll();
            log.info("기존 상품 {}건 삭제 후 재생성", existing);
        }

        Random random = new Random(42);
        List<String> categories = new ArrayList<>(CATEGORY_ITEMS.keySet());
        List<Product> batch = new ArrayList<>(BATCH_SIZE);
        int saved = 0;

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
            long price = (1 + random.nextInt(500)) * 1000L;

            batch.add(Product.builder()
                    .name(name)
                    .description(description)
                    .brand(brand)
                    .category(category)
                    .price(price)
                    .build());

            if (batch.size() == BATCH_SIZE) {
                productRepository.saveAll(batch);
                saved += batch.size();
                log.info("샘플 상품 배치 저장: {}/{}", saved, TOTAL);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            productRepository.saveAll(batch);
            saved += batch.size();
            log.info("샘플 상품 배치 저장: {}/{}", saved, TOTAL);
        }
        log.info("샘플 상품 {}건 생성 완료", saved);
    }
}
