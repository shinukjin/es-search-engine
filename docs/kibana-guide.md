# Kibana 사용법

Kibana는 Elasticsearch(ES) 데이터를 **눈으로 보고, 쿼리를 직접 날려 보는 웹 도구**입니다.
이 프로젝트에서는 "앱을 거치지 않고 ES를 직접 들여다보는 용도"로 씁니다. 검색이 이상할 때 원인을 찾는 가장 빠른 방법입니다.

- 주소: http://localhost:5601
- 로그인: 없음 (개발용으로 보안을 꺼 둠)
- 영어 화면이 불편하면 한국어 관리 화면 http://localhost:8080/admin 에서 상태, 분석기, 검색 점수, 통계를 볼 수 있습니다.
- 전제: `docker compose up -d` 실행 후 **1~2분** 기다려야 합니다. 처음에는 "Kibana server is not ready yet"이 보일 수 있습니다.
- 메뉴 이름은 Kibana 버전에 따라 조금 다를 수 있습니다. 아래는 이 프로젝트의 9.5.6 기준입니다.

---

## 1. 어떤 상황에 무엇을 쓰나

| 하고 싶은 일 | 사용할 메뉴 |
|---|---|
| 쿼리를 직접 실행, 분석 결과 확인 | **Dev Tools > Console** (가장 많이 씀) |
| 데이터를 표처럼 훑어보기, 필터 | **Discover** (Data View 필요) |
| 인덱스 목록, 문서 수, 용량, 설정 확인 | **Stack Management > Index Management** |
| 검색어가 왜 느린지 분석 | **Dev Tools > Search Profiler** |
| 차트/대시보드 | **Dashboards, Visualize (Lens)** |

> 검색 로그(`search_log`)와 상품 원본은 **MSSQL**에 있어서 Kibana에는 보이지 않습니다. Kibana에는 ES의 `products` 인덱스(검색용 사본)만 있습니다.

---

## 2. Dev Tools Console (핵심)

### 2-1. 여는 방법
왼쪽 메뉴(햄버거 아이콘) > **Management > Dev Tools**, 또는 주소창에 직접 입력:
`http://localhost:5601/app/dev_tools#/console`

### 2-2. 화면 구성
- **왼쪽**: 요청을 쓰는 창
- **오른쪽**: 응답이 나오는 창

### 2-3. 요청 쓰는 법
`HTTP메서드 경로` 한 줄 + (필요하면) JSON 본문입니다.

```json
GET products/_search
{
  "query": { "match": { "name": "이어폰" } }
}
```

- 실행: 요청 안에 커서를 두고 **Ctrl + Enter** (또는 ▶ 버튼)
- 자동 들여쓰기: **Ctrl + I**
- 자동완성: 입력 중 **Ctrl + Space** (필드 이름, 쿼리 종류를 추천해 줌)
- 주석: `//` 한 줄 주석 가능
- 한 화면에 여러 요청을 써 두고, 실행하고 싶은 요청에 커서를 두고 실행하면 그 요청만 실행됩니다.
- "Copy as cURL"(요청 오른쪽 렌치 아이콘)으로 터미널용 명령을 복사할 수 있습니다.

---

## 3. 이 프로젝트에서 자주 쓰는 요청 모음

### 3-1. 상태 점검

```json
// 클러스터 상태: green 이면 정상 (이 프로젝트는 레플리카 0이라 green)
GET _cluster/health

// 인덱스 목록과 문서 수 (products 가 1000 건인지)
GET _cat/indices?v

// 설치된 플러그인 (analysis-nori 가 보여야 함)
GET _cat/plugins?v

// 문서 수만 빠르게
GET products/_count
```

### 3-2. 인덱스 설계 확인

```json
// 매핑(필드 타입, 서브필드)
GET products/_mapping

// 분석기 설정
GET products/_settings
```

### 3-3. 분석 결과 확인 (검색이 이상할 때 가장 먼저)

```json
// 한글 분석: 삼성 | 무선 | 이어폰 으로 나뉘는지
POST products/_analyze
{ "analyzer": "korean", "text": "삼성 무선이어폰" }

// 자동완성 색인 term (삼, 삼성, 무, 무선 ...)
POST products/_analyze
{ "analyzer": "autocomplete_index", "text": "삼성 무선" }
```
응답의 `tokens[].token`이 역색인에 저장되는 단어입니다. 이 단어가 문서와 검색어 양쪽에서 같아야 검색됩니다.

### 3-4. 검색 (앱이 보내는 쿼리와 동일)

```json
// 앱의 GET /api/search 와 같은 쿼리
GET products/_search
{
  "size": 5,
  "track_total_hits": true,
  "query": {
    "multi_match": {
      "query": "이어폰",
      "fields": ["name^3", "brand^2", "description", "category"]
    }
  }
}
```
응답 읽는 법:
- `hits.total.value`: 전체 일치 건수
- `hits.hits[]._score`: 관련도 점수 (클수록 위)
- `hits.hits[]._source`: 저장된 원본 필드

```json
// 앱의 자동완성과 같은 쿼리
GET products/_search
{
  "size": 5,
  "_source": ["name"],
  "query": { "match": { "name.autocomplete": { "query": "삼성 무", "operator": "and" } } }
}
```

### 3-5. 점수가 왜 이렇게 나왔는지

```json
GET products/_search
{
  "size": 1,
  "explain": true,
  "query": { "multi_match": { "query": "이어폰", "fields": ["name^3", "description"] } }
}
```
응답의 `_explanation`에 필드별 점수와 가중치 계산이 단계별로 나옵니다.

### 3-6. 필터, 집계 (앱에는 없지만 ES로 해볼 수 있음)

```json
// 가격 20만원 이하 + 이어폰 검색
GET products/_search
{
  "size": 3,
  "query": {
    "bool": {
      "must":   [ { "match": { "name": "이어폰" } } ],
      "filter": [ { "range": { "price": { "lte": 200000 } } } ]
    }
  }
}

// 카테고리별 상품 수
GET products/_search
{
  "size": 0,
  "aggs": { "by_category": { "terms": { "field": "category" } } }
}

// 브랜드별 평균 가격 (brand.keyword 서브필드 사용)
GET products/_search
{
  "size": 0,
  "aggs": {
    "by_brand": {
      "terms": { "field": "brand.keyword" },
      "aggs": { "avg_price": { "avg": { "field": "price" } } }
    }
  }
}
```
`category`는 `keyword`, 브랜드는 `brand.keyword`라서 집계가 됩니다. `text` 필드(`name`)로는 집계할 수 없습니다.

### 3-7. 문서 하나 보기

```json
// _id 는 MSSQL product.id 와 같음
GET products/_doc/15
```

### 3-8. SQL로 조회 (SQL에 익숙하다면)

```json
POST _sql?format=txt
{ "query": "SELECT name, price FROM products WHERE price < 20000 ORDER BY price LIMIT 5" }
```

---

## 4. Discover: 데이터 훑어보기

처음 한 번 **Data View**를 만들어야 합니다.

1. 왼쪽 메뉴 > **Management > Stack Management > Data Views** (환경에 따라 *Kibana > Data Views*)
2. **Create data view**
3. Name: `products`, Index pattern: `products`
4. Timestamp field: **"I don't want to use the time filter"** 선택
   (`products`에는 날짜 필드를 넣지 않았기 때문입니다)
5. **Save data view to Kibana**

이후 **Discover**에서 `products` Data View를 고르면 다음을 할 수 있습니다.
- 왼쪽 필드 목록에서 필드를 추가해 표처럼 보기
- 위쪽 검색창에 KQL 입력: `name: 이어폰`, `category: "주방용품" and price < 50000`
- 필드 값을 클릭해 필터 추가
- 정렬, 컬럼 선택

> Discover의 검색은 ES 쿼리로 변환되어 실행됩니다. 앱의 검색과 완전히 같지는 않으므로, 앱 결과와 비교하려면 Dev Tools에서 3-4의 쿼리를 쓰세요.

---

## 5. Index Management: 인덱스 상태 보기

**Stack Management > Index Management > Indices**
- `products`의 문서 수, 저장 용량, 상태(health), 샤드 수 확인
- 인덱스를 클릭하면 Settings, Mappings, Stats 탭에서 설정을 눈으로 확인

---

## 6. Search Profiler: 느린 쿼리 분석

**Dev Tools > Search Profiler**
1. 인덱스 `products` 입력
2. Query 칸에 `{ "query": { "match": { "name": "이어폰" } } }` 입력
3. **Profile** 실행 -> 어떤 단계에서 시간이 걸렸는지 트리로 표시됩니다.
데이터가 1,000건이라 지금은 의미가 크지 않고, 수십만 건 이상에서 유용합니다.

---

## 7. 문제 해결

| 증상 | 확인/해결 |
|---|---|
| 5601 접속이 안 됨 | `docker compose ps`에서 `se-kibana`, `se-elasticsearch`가 Up인지. Docker Desktop이 꺼져 있지 않은지 확인 |
| "Kibana server is not ready yet" | 기동에 1~2분 걸립니다. ES가 healthy 이후에 Kibana가 올라옵니다. 계속되면 `docker logs se-kibana` |
| `index_not_found_exception` | 아직 색인 전입니다. 테스트 화면의 "전체 색인 실행" 또는 `POST /api/admin/index/products` |
| `_cat/indices`에 products가 없음 | 위와 동일 |
| 검색이 안 나옴 | 3-3으로 `_analyze` 확인. 필드가 `keyword`(`category`)인데 부분 단어로 찾고 있지 않은지 |
| `status: yellow` | 레플리카가 배정되지 않은 상태. 이 프로젝트는 `number_of_replicas: 0`이라 보통 green |

---

## 8. 주의사항

- **Dev Tools는 데이터를 수정/삭제할 수 있습니다.** `DELETE products`를 실행하면 인덱스가 사라집니다. (복구는 "전체 색인 실행"으로 가능하지만, MSSQL 원본은 안전합니다.)
- 인덱스 매핑을 Dev Tools에서 직접 바꾸면 앱의 설정 파일([product-mappings.json](../src/main/resources/elasticsearch/product-mappings.json))과 달라집니다. "전체 색인 실행"을 하면 파일 기준으로 다시 만들어지므로, 설계 변경은 항상 **JSON 파일을 수정한 뒤 재색인**하세요.
- 운영 환경에서는 Kibana 접근에 인증을 반드시 켜야 합니다. 지금 설정(`xpack.security.enabled=false`)은 개발용입니다.

관련 문서: [elasticsearch-basics.md](elasticsearch-basics.md), [how-it-works.md](how-it-works.md)
