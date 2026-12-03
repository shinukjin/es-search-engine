# search-engine

Elasticsearch 기반 검색엔진. 단계별 구축 중. 샘플 도메인: 상품(Product).

## 스택
- Spring Boot 4.2.0 (Gradle, Java 21), Spring Data JPA, Spring Data Elasticsearch 6.2 (client 9.5.6)
- MSSQL 2022 (Docker), Elasticsearch 9.5.6 + analysis-nori (Docker, `.env`의 ES_VERSION), Kibana
- springdoc-openapi-starter-webmvc-ui 3.2.1 (Boot 4용)
- Thymeleaf 테스트 화면, springdoc-openapi (Swagger)
- 패키지: `com.example.searchengine` (config / product / search / searchlog / index / web)

## 실행
- 인프라: `docker compose up -d`
- 앱: `./gradlew bootRun`
- Swagger: `/swagger-ui.html`, 테스트 화면: `/`, 관리 화면: `/admin`

## 응답/토큰 규칙
- 항상 한국어. 간결하게: 인사/서론/요약 반복/마무리 멘트 금지. 결론 먼저.
- 코드·경로·명령·에러는 원문 그대로.
- 코드 변경은 바뀐 부분만 보여주고 파일 전체 출력 금지 (새 파일 제외).
- 파일 탐색은 `cavecrew-investigator`, 1~2개 파일 소규모 수정은 `cavecrew-builder`에 위임.
- 이미 읽은 파일 재독 금지. 이 문서의 구조/단계 정보를 신뢰하고 재탐색하지 않는다.

## 진행 규칙
- 단계(Phase)별로 진행. 한 단계 끝나면 변경 요약만 보고하고 "검증(빌드/실행)할까요?" 확인.
  - 승인 시 최소 검증만 수행. 거절 시 바로 다음 단계.
- 단위 테스트 코드는 작성하지 않는다 (필요 시 사용자에게 확인).
- 계획에 없는 기능/의존성 추가 전 반드시 사용자 확인.
- 범위 밖(제외): 하이라이팅/페이징, 증분 동기화, alias 무중단 재색인, 필터/집계, 동의어 사전.
- 개발용 설정(`xpack.security.enabled=false`, `ddl-auto: update`)은 운영 사용 금지.

## 현재 진행 단계
- [x] Phase 0: 규칙 파일 (`.cursor/rules/project.mdc`, `CLAUDE.md`)
- [x] Phase 0-1: `docs/elasticsearch-basics.md`
- [x] Phase 1: Docker Compose (ES+Nori, Kibana, MSSQL, mssql-init)
- [x] Phase 2: Spring Boot Gradle 프로젝트 + application.yml
- [x] Phase 3: Product 엔티티/리포지토리 + 더미 데이터 로더 (~1,000건)
- [x] Phase 4: Nori/edge_ngram 인덱스, ProductDocument, IndexService, `POST /api/admin/index/products`
- [x] Phase 5: `GET /api/search`
- [x] Phase 6: `GET /api/search/autocomplete`
- [x] Phase 7: 검색 로그(@Async) + `GET /api/search/popular`
- [x] Phase 8: Swagger 어노테이션
- [x] Phase 9: Thymeleaf 테스트 화면 (`/`, `templates/search.html`, `static/js/search.js`)
- [x] 한국어 관리 화면 `/admin` (대시보드/분석기/검색 디버그/설정·매핑/통계/검색 로그). 컨트롤러 `admin/`, API `/api/admin/*`(읽기 전용, 인증 없음), 템플릿 `templates/admin/`, JS `static/js/admin/`, Chart.js는 `static/js/vendor/`에 로컬 포함
- 모든 Phase 완료. 이후 개선은 사용자 확인 후 진행.

## 주의점
- MSSQL 한글: `hibernate.use_nationalized_character_data: true` (NVARCHAR)
- Docker MSSQL 호스트 포트는 14330 (호스트 1433은 로컬 SQL Server 사용 중)
- MSSQL JDBC URL: `encrypt=true;trustServerCertificate=true`
- ES 인덱스 `products`: 분석기 `korean`(nori), 자동완성 필드 `name.autocomplete` (색인 `autocomplete_index`, 검색 `autocomplete_search`). 전체 색인 후 1,000건 확인됨
- ES 이미지/Kibana/Spring Data ES 클라이언트 버전 일치 필수 (Boot 4.2.0 = 9.5.6)
- Boot 4: 모듈형 스타터 (`spring-boot-starter-webmvc` 등). 생성된 기본 테스트 클래스는 삭제함
- 검색 로그 저장은 `@Async` (`@EnableAsync`)
- 컨트롤러 파라미터 검증(`@NotBlank` 등)은 클래스에 `@Validated`를 붙이지 말 것 (붙이면 400이 아니라 500 응답)
- `.env`는 git 제외. 새 환경은 `.env.example` 복사
