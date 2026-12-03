# 배포와 설정

## 실행 방식

| 방식 | 명령 | 메타 DB |
|---|---|---|
| 데모(개발) | `docker compose up -d` 후 `./gradlew bootRun` | Docker MSSQL, 샘플 데이터 포함 (`demo` 프로파일) |
| 단독 jar | `java -jar build/libs/search-engine.jar` | H2 파일 (`./data/search-meta`) |
| Docker 이미지 | `docker compose --profile app up -d --build` | H2 파일 (볼륨 `app-data`) |

jar 빌드: `./gradlew bootJar` (결과: `build/libs/search-engine.jar`). Java 21이 필요하다.

단독 실행과 Docker 이미지는 샘플 데이터와 샘플 인덱스 정의를 만들지 않는다. 처음에는 정의가 비어 있다.

## 필수 준비
1. Elasticsearch 9.x + `analysis-nori` 플러그인 (앱의 Elasticsearch 클라이언트와 메이저/마이너 버전을 맞춘다. 현재 9.5.6).
2. 인덱스 정의 등록: 아래 둘 중 하나.
   - `config/indexes/*.json` 파일을 두고 기동한다 (같은 이름이 이미 있으면 건너뛴다). 예시: `config/indexes/jdbc-example.json.example`.
   - 기동 후 `/admin/indexes` 화면에서 정의 JSON을 저장한다.
3. 전체 색인 1회 실행 (`/admin/indexes` 의 "전체 색인" 또는 `POST /api/admin/indexes/{name}/reindex`).
4. 증분 동기화를 쓰려면 정의의 소스 옵션에 `updatedColumn`을 지정한다. `syncIntervalSeconds`를 지정하면 자동 주기 실행(최소 10초).

## 환경변수 (Spring 표준 이름)

| 변수 | 의미 | 기본값 |
|---|---|---|
| `SPRING_ELASTICSEARCH_URIS` | ES 주소 | `http://localhost:9200` |
| `SPRING_ELASTICSEARCH_USERNAME` / `SPRING_ELASTICSEARCH_PASSWORD` | ES 인증 | 없음 |
| `SPRING_DATASOURCE_URL` | 메타 DB (정의, 로그, 동기화 상태) | `jdbc:h2:file:./data/search-meta` |
| `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` | 메타 DB 계정 | `sa` / 없음 |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | 스키마 관리 (`update`, `validate`, `none`) | `update` |
| `SPRING_JPA_PROPERTIES_HIBERNATE_USE_NATIONALIZED_CHARACTER_DATA` | MSSQL 메타 DB에서 한글 사용 시 `true` | `false` |
| `SEARCH_DEFINITIONS_DIR` | 인덱스 정의 JSON 폴더 | `./config/indexes` |
| `SEARCH_SYNC_POLL_MS` | 주기 동기화 확인 간격(ms) | `10000` |
| `SEARCH_CORS_ALLOWED_ORIGINS` | 브라우저에서 검색 API/위젯을 호출할 사이트 출처 (쉼표 구분). 비우면 허용 안 함. `docs/client-api.md` | 없음 |
| `SEARCH_ADMIN_USERNAME` | 관리자 아이디 | `admin` |
| `SEARCH_ADMIN_PASSWORD` | 관리자 비밀번호. 비우면 demo 프로파일은 인증 없음, 그 외에는 기동 로그에 임시 비밀번호 출력 | 없음 |
| `SEARCH_ADMIN_API_KEY` | 스크립트용 관리 API 키 (`X-Admin-Key` 헤더) | 없음 |
| `SERVER_PORT` | 포트 | `8080` |

메타 DB를 외부 RDBMS로 바꾸려면 `SPRING_DATASOURCE_URL` 등을 MSSQL, MySQL, PostgreSQL 값으로 지정한다. 드라이버는 jar에 포함되어 있다.

소스 DB 비밀번호는 정의에 쓰지 않고, 정의의 `passwordEnv`에 환경변수 이름을 적은 뒤 그 환경변수를 앱에 전달한다.

## 소스 옵션 (`sourceType: "jdbc"`)

| 옵션 | 필수 | 설명 |
|---|---|---|
| `url` | O | `jdbc:sqlserver:`, `jdbc:mysql:`, `jdbc:postgresql:` 중 하나로 시작 |
| `username` | O | 읽기 전용 계정 권장 |
| `passwordEnv` | O | 비밀번호를 담은 환경변수 이름 |
| `table` | O | `스키마.테이블` 가능 |
| `keyColumn` | O | 문서 id로 쓸 컬럼 (오름차순 정렬 가능해야 함) |
| `updatedColumn` | 증분 시 | 변경 시각 컬럼 (`datetime`/`timestamp` 계열) |
| `deletedColumn` | 선택 | 값이 있고 0/false가 아니면 삭제로 처리 |
| `syncIntervalSeconds` | 선택 | 자동 증분 주기(초). 비우거나 0이면 수동 |
| `map.{필드명}` | 선택 | 필드와 컬럼 이름이 다를 때 `컬럼명` 지정 |

하드 삭제(행 삭제)는 증분으로 감지되지 않는다. 필요하면 `deletedColumn`을 쓰거나 주기적으로 전체 색인을 실행한다.

## 인증

**관리 화면(`/admin/**`)과 관리 API(`/api/admin/**`)**
- 브라우저는 HTTP Basic(`SEARCH_ADMIN_USERNAME` / `SEARCH_ADMIN_PASSWORD`), 스크립트는 `X-Admin-Key` 헤더.
- Basic으로 상태를 바꾸는 요청(POST/PUT/DELETE)은 `X-Requested-With` 헤더가 필요하다(CSRF 방어). 관리 화면은 자동으로 보낸다. Swagger UI에서 관리 API를 시험하려면 `X-Admin-Key`를 쓴다.
- 비밀번호는 HTTPS(리버스 프록시)로만 전달하세요. Basic은 암호화가 아니다.

**검색 API(`/api/search*`, `/api/indexes/**`)**
- 기본은 공개다. `/admin/api-keys` 에서 클라이언트별 키를 발급하고 "검색 API 키 필수"를 켜면 `X-API-Key: 키`(또는 `Authorization: Bearer 키`)가 필요하다.
- 키마다 사용할 수 있는 인덱스와 만료일을 지정할 수 있고, 끄거나 삭제하면 즉시 적용된다. 키 원문은 발급 때 한 번만 보이며 서버에는 해시만 저장한다.
- 활성 키가 없으면 "필수"를 켤 수 없고, 마지막 키를 삭제하면 자동으로 공개로 돌아간다(잠김 방지).
- 키가 필수일 때 이 서버의 검색 화면(`/`)은 키 입력을 요청한다.

## 헬스체크
`/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` (인증 없음, 상태만 노출).

## 운영 시 주의
- `xpack.security.enabled=false`(개발용 ES 설정)와 `ddl-auto: update`는 운영에서 사용하지 않는다.
- H2 메타 DB는 단일 인스턴스 용도다. 여러 인스턴스로 확장하려면 외부 RDBMS를 쓴다.
