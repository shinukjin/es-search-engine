# 솔루션화 개발 계획

## 목표
설정(yml, 관리 UI)만 맞추면 상품이 아닌 도메인도 코드 수정 없이 검색되는 형태로 만든다. 한 인스턴스가 여러 인덱스(도메인)를 서비스한다. Docker 이미지와 단독 실행 jar를 모두 제공한다.

## 확정된 결정
| 항목 | 결정 |
|---|---|
| 증분 동기화 | 포함. 변경 시각 컬럼(`updatedAt` 등) 기준 |
| 다중 인덱스 | 지원. 처음부터 설계에 포함 |
| 소스 DB | MSSQL, MySQL, PostgreSQL |
| 배포 | Docker 이미지 + 단독 실행 jar |
| 하이라이팅, 페이징, 필터/집계, 동의어 | S1 이후 범위 재조정하여 포함 |

## 현재 결합 지점
| 결합 | 위치 | 해소 방향 |
|---|---|---|
| 상품 고정 문서 모델 | `ProductDocument`, `Product`, `ProductRepository` | 정의 기반 동적 문서(`Map`) |
| 고정 필드명 | `SearchService`, 인덱스 매핑 | 설정으로 필드와 역할 지정 |
| 데이터 원천 MSSQL 고정 | `IndexService`, `application.yml` | 소스 커넥터 추상화 |
| 샘플 로더 상시 동작 | `SampleDataLoader`, `SampleSearchLogLoader` | `demo` 프로파일로 분리 |
| 인증 없는 관리 API | `/api/admin/*` | 인증 추가 |
| UI 문구/필드 하드코딩 | `search.js`, 템플릿 | 정의 기반 렌더링 |

## 단계

### S1. 도메인 일반화와 다중 인덱스
- 인덱스 정의(`IndexDefinition`): `name`(논리 이름), `esIndex`, `fields[]`, `source`, `search`(기본 size 등).
- 필드(`FieldDef`): `name`, `type`(text/keyword/integer/long/double/date/boolean), `analyzer`, `boost`, `searchable`, `autocomplete`, `role`(title/subtitle/body/price/image/tag/date).
- 정의 저장소: MSSQL `index_definition` 테이블(JSON 컬럼)을 기본으로 하고, 기동 시 yml 정의를 시드로 읽는다. 관리 UI와 API로 수정한다.
- 문서 모델은 `Map<String,Object>`. 매핑과 `multi_match` 쿼리는 정의에서 생성한다.
- API는 인덱스 이름을 받는다: `GET /api/indexes/{name}/search`, `/autocomplete`, `/popular`. 기존 `/api/search`는 기본 인덱스로 위임해 호환을 유지한다.
- 검색 로그에 `indexName` 컬럼을 추가한다.
- 상품은 데모 정의 1개로 이관한다.
- 검증: 상품 정의로 기존 검색 결과와 동일한지 비교한다. 두 번째 샘플 정의(예: 문서/게시글)를 추가해 코드 변경 없이 검색되는지 확인한다.

### S2. 데이터 소스 커넥터와 증분 동기화
- 인터페이스 `SourceConnector`: `count()`, `fetchPage(cursor)`, `fetchChanged(since, cursor)`.
- 1차 구현 `JdbcSourceConnector`: URL, 계정, SQL(또는 테이블), 키 컬럼, 변경 시각 컬럼, 컬럼-필드 매핑을 정의에 설정. MSSQL, MySQL, PostgreSQL 드라이버 포함. 페이징은 키 기반(keyset)으로 한다.
- 전체 색인: 새 인덱스를 만들어 채운 뒤 교체하는 방식은 범위 재조정 후 결정한다. 우선은 기존 방식(삭제 후 재생성)을 유지한다.
- 증분: 마지막 성공 시각을 `sync_state`에 저장하고 주기 실행(스케줄) 또는 수동 실행. 삭제 반영은 소프트 삭제 컬럼 또는 주기적 전체 대조로 처리한다.
- 비밀번호는 환경변수로 참조한다. 정의에 평문 저장하지 않는다.
- CSV/JSON 파일 소스는 후순위.

### S3. 설정 외부화와 패키징
- `application.yml`을 환경변수 기반으로 정리(ES URI, ES 인증, 메타 DB, 정의 경로).
- 메타 DB(정의, 로그, 동기화 상태)는 MSSQL 고정을 풀고 H2(단독 실행용)와 외부 RDBMS 중 선택 가능하게 한다.
- `bootJar` 단독 실행(`java -jar` + 환경변수)과 `Dockerfile`, 앱 포함 `docker-compose`를 제공한다.
- 샘플 데이터 로더는 `demo` 프로파일에서만 동작한다.
- 검증: 새 PC에서 설정 파일 하나로 기동되는지 확인한다.

### S4. 보안과 운영
- 관리 API와 `/admin` 인증(API Key 또는 Basic).
- ES 보안 연동, `ddl-auto: validate`, 헬스체크, 로그 설정.
- 검색 API의 클라이언트별 키 도입 여부는 S4 시작 시 결정한다.

### S5. 관리 콘솔 일반화
- "인덱스 정의" 화면: 필드 추가/수정, 소스 연결 테스트, 미리보기, 재색인, 증분 동기화 상태.
- 인덱스 선택 드롭다운을 모든 관리 화면에 추가(매핑, 디버그, 통계, 로그 등).
- 검색 화면은 `role`에 따라 카드를 그린다.

### S6. 검색 기능 확장
- 하이라이팅, 페이징, 필터/집계(패싯), 동의어 사전. 우선순위는 S1 이후 정한다.

### S7. 임베딩 (선택)
- `<script src=".../widget.js">` 한 줄로 자동완성과 결과 UI 삽입. CORS 설정과 클라이언트용 API 문서.

## 순서
S1 → S2 → S3 순서로 진행한다(여기까지가 최소 솔루션). S4는 S3 직후, S5는 S1과 병행 가능한 부분부터, S6와 S7은 이후에 한다.

## 위험과 주의
- S1은 기존 화면 전체(검색, 관리 6개 화면)에 영향을 준다. 상품 정의를 데모로 고정해 회귀를 확인하면서 진행한다.
- 정의 변경(필드 타입, 분석기)은 재색인이 필요하다. 변경 시 UI에서 재색인 필요 상태를 알려야 한다.
- 소스 DB 계정은 읽기 전용 계정을 권장한다.
- 개발용 설정(`xpack.security.enabled=false`, `ddl-auto: update`)은 운영 사용 금지.
