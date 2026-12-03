# search-engine

Elasticsearch(Nori 한글 분석기) + Spring Boot + MSSQL 기반 상품 검색엔진 예제.

## 구성
- Spring Boot 4.2.0 (Gradle, Java 21), Spring Data JPA / Elasticsearch
- Elasticsearch 9.5.6 + analysis-nori, Kibana, MSSQL 2022 (Docker Compose)
- 기능: 전체 색인, 검색, 자동완성, 검색 로그 + 인기 검색어, Swagger, Thymeleaf 테스트 화면

## 실행
```bash
cp .env.example .env        # Windows PowerShell: Copy-Item .env.example .env
docker compose up -d --build
./gradlew bootRun           # Windows: gradlew.bat bootRun
```
앱 최초 기동 시 상품 더미 데이터 1,000건이 MSSQL에 생성됩니다. 이후 아래 중 하나로 ES에 색인합니다.
- 테스트 화면의 "전체 색인 실행" 버튼
- `POST /api/admin/index/products`

## 접속 URL
| 대상 | URL |
|---|---|
| 테스트 화면 | http://localhost:8080/ |
| 한국어 관리 화면 | http://localhost:8080/admin (대시보드, 분석기 테스트, 검색 디버그, 설정/매핑, 통계, 검색 로그) |
| Swagger | http://localhost:8080/swagger-ui.html |
| Kibana | http://localhost:5601 |
| Elasticsearch | http://localhost:9200 |
| MSSQL | localhost:14330 (sa / `.env`의 `MSSQL_SA_PASSWORD`, DB `searchdb`) |

## API
| Method | Path | 설명 |
|---|---|---|
| POST | `/api/admin/index/products` | 상품 전체 색인 (인덱스 삭제 후 재생성) |
| GET | `/api/search?q=&size=20` | 상품 검색 |
| GET | `/api/search/autocomplete?q=&size=10` | 자동완성 |
| GET | `/api/search/popular?days=7&size=10` | 인기 검색어 (MSSQL) |
| GET | `/api/admin/logs/analysis?days=7` | 검색 로그 ES 분석 (`search_logs`) |
| GET/PUT | `/api/admin/config/search` | 검색 프로파일 (중요도·AND/OR·fuzziness 등, 즉시 반영) |
| GET/PUT | `/api/admin/config/index` | 색인 프로파일 (settings/mappings, 재색인 필요) |

## 참고
- ES 인덱스: `products`(상품 검색), `search_logs`(검색 로그 분석, 앱 기동 시 최대 10만 건 시드)
- 호스트 1433 포트를 로컬 SQL Server가 쓰는 경우를 피하려고 Docker MSSQL은 14330 포트로 노출합니다.
- 개발용 설정(ES 보안 비활성화, `ddl-auto: update`)은 운영에서 사용하지 마세요.
- Elasticsearch 개념은 [docs/elasticsearch-basics.md](docs/elasticsearch-basics.md), 이 프로젝트의 동작 방식은 [docs/how-it-works.md](docs/how-it-works.md), Kibana 사용법은 [docs/kibana-guide.md](docs/kibana-guide.md)를 참고하세요.
