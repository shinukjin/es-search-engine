# 검색엔진 동작 원리와 현재 구현 방식

이 문서는 **"Elasticsearch가 내부에서 어떻게 검색하는가(원리)"** 와 **"이 프로젝트가 그 원리를 어떻게 쓰고 있는가(구현)"** 를 코드 기준으로 설명합니다.
용어가 낯설면 먼저 [elasticsearch-basics.md](elasticsearch-basics.md)를 보세요.

---

## 1. 전체 그림

```mermaid
flowchart LR
    Browser["브라우저 / Swagger"] --> App["Spring Boot"]
    App -->|"JPA: 상품 원본, 검색 로그"| MSSQL[(MSSQL)]
    App -->|"색인, 검색, 자동완성"| ES[(Elasticsearch products 인덱스)]
    Kibana["Kibana"] --> ES
```

| 저장소 | 역할 | 이유 |
|---|---|---|
| MSSQL | 상품 **원본(Source of Truth)**, 검색 로그 | 트랜잭션, 정합성 |
| Elasticsearch | 검색용 **사본** | 형태소 분석, 빠른 전문 검색, 관련도 점수 |

핵심 규칙: **ES는 MSSQL을 자동으로 따라가지 않습니다.** 상품이 바뀌어도 "전체 색인"을 다시 실행해야 검색에 반영됩니다. (증분 동기화는 이번 범위 밖)

---

## 2. Elasticsearch가 검색하는 원리

### 2-1. 역색인(Inverted Index)
RDB의 `LIKE '%이어폰%'`는 모든 행을 훑습니다. ES는 **색인할 때 미리 "단어 -> 문서 목록" 표를 만들어 둡니다.**

| 문서 | name |
|---|---|
| 15 | 엘지 올인원 무선 이어폰 W972 |
| 78 | 샤오미 프리미엄 무선 이어폰 G513 |
| 12 | 삼성 미니 프라이팬 G405 |

색인 결과(역색인, 일부):

| 단어(term) | 문서 목록 |
|---|---|
| 무선 | 15, 78 |
| 이어폰 | 15, 78 |
| 프라이팬 | 12 |
| 삼성 | 12 |

"이어폰" 검색 = 표에서 한 줄만 찾으면 끝입니다. 문서가 100만 건이어도 표 조회라 빠릅니다.

### 2-2. 분석기(Analyzer): 문장을 단어로 쪼개는 규칙
역색인의 "단어"는 **분석기**가 만듭니다. 색인할 때와 검색할 때 **같은 규칙으로** 쪼개야 서로 만납니다.

```mermaid
flowchart LR
    Text["원문: 삼성 무선이어폰"] --> Tok["tokenizer: nori_tokenizer mixed"]
    Tok --> F1["filter: nori_readingform"]
    F1 --> F2["filter: lowercase"]
    F2 --> Terms["term: 삼성, 무선, 이어폰"]
```

이 프로젝트에서 실제로 확인한 결과: `삼성 무선이어폰` -> `삼성 | 무선 | 이어폰`.
"무선이어폰"을 붙여 써도 "이어폰"으로 검색됩니다. 한국어는 조사/복합어 때문에 공백 기준 분리로는 부족해서 Nori 형태소 분석기를 씁니다.

### 2-3. 관련도 점수(BM25)
결과 순서는 `_score`로 정해집니다. 직관적으로 다음이 점수를 올립니다.
- 검색어가 문서에 **여러 번** 나올수록
- 그 단어가 전체 문서에서 **드물수록** (흔한 단어는 가치가 낮음)
- 짧은 필드에서 발견될수록
- 필드 가중치(boost)가 클수록 (`name^3`)

---

## 3. 이 프로젝트의 인덱스 설계

설정 파일: [product-settings.json](../src/main/resources/elasticsearch/product-settings.json), [product-mappings.json](../src/main/resources/elasticsearch/product-mappings.json)

### 3-1. 분석기 3종

| 이름 | 구성 | 용도 |
|---|---|---|
| `korean` | `nori_tokenizer(mixed)` + `nori_readingform` + `lowercase` | 일반 검색(이름, 설명, 브랜드) |
| `autocomplete_index` | `standard` + `lowercase` + `edge_ngram(1~20)` | 자동완성용 **색인** |
| `autocomplete_search` | `standard` + `lowercase` | 자동완성용 **검색** |

### 3-2. 필드 매핑

| 필드 | 타입 | 설명 |
|---|---|---|
| `name` | `text` (`korean`) | 형태소 분석되어 부분 단어 검색 가능 |
| `name.autocomplete` | `text` 서브필드 | 같은 name을 edge_ngram으로 한 번 더 색인 |
| `description` | `text` (`korean`) | 설명 검색 |
| `brand` | `text` (`korean`) + `brand.keyword` | 검색용 + 정확 일치/집계용 |
| `category` | `keyword` | 분석하지 않음. **완전히 같은 값만** 일치 |
| `price` | `long` | 숫자 |

`text`는 쪼개서 검색, `keyword`는 통째로 비교입니다. `category`에 "전자"만 입력해도 "전자기기"가 안 나오는 이유입니다.

### 3-3. 샤드/레플리카
`number_of_shards: 1`, `number_of_replicas: 0`. 노드가 하나라서 레플리카를 두면 배정할 곳이 없어 클러스터가 `yellow`가 되므로 0으로 설정했습니다.

---

## 4. 동작 흐름 1: 전체 색인

`POST /api/admin/index/products` -> [IndexService.reindexAll()](../src/main/java/com/example/searchengine/index/IndexService.java)

```mermaid
sequenceDiagram
    participant U as 호출자
    participant S as IndexService
    participant DB as MSSQL
    participant ES as Elasticsearch
    U->>S: POST /api/admin/index/products
    S->>ES: products 인덱스 삭제 (있으면)
    S->>ES: settings + mappings로 인덱스 생성
    loop 500건씩
        S->>DB: 상품 페이지 조회
        S->>ES: bulk 색인
    end
    S->>ES: refresh
    S-->>U: indexed 건수, tookMs
```

- **삭제 후 재생성**: 매핑(분석기)을 바꾸면 기존 데이터에는 적용되지 않기 때문에 인덱스를 새로 만듭니다.
- **bulk**: 500건을 한 번의 요청으로 보내 네트워크 왕복을 줄입니다. (1,000건 약 4초)
- **refresh**: ES는 색인 직후가 아니라 refresh 이후에 검색에 노출됩니다. 마지막에 명시적으로 호출해 바로 검색되게 합니다.
- 문서 ID는 상품 `id`를 문자열로 사용합니다. 같은 ID로 다시 저장하면 덮어씁니다.

---

## 5. 동작 흐름 2: 검색

`GET /api/search?q=이어폰&size=20` -> [SearchService.search()](../src/main/java/com/example/searchengine/search/SearchService.java)

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant C as SearchController
    participant S as SearchService
    participant ES as Elasticsearch
    participant L as SearchLogService
    participant DB as MSSQL
    B->>C: GET /api/search?q=이어폰
    C->>S: search(q, size)
    S->>ES: multi_match 쿼리
    ES-->>S: 총 건수 + 상위 N건
    S-->>C: SearchResult
    C-)L: saveAsync(q, total)
    C-->>B: JSON 응답
    L->>DB: search_log INSERT (비동기)
```

실제로 ES에 전달되는 쿼리(Kibana Dev Tools에서 그대로 실행 가능):

```json
GET products/_search
{
  "size": 20,
  "track_total_hits": true,
  "query": {
    "multi_match": {
      "query": "이어폰",
      "fields": ["name^3", "brand^2", "description", "category"]
    }
  }
}
```

동작 설명:
1. 검색어 `이어폰`을 `korean` 분석기로 쪼갭니다.
2. 4개 필드 각각의 역색인에서 term을 찾습니다.
3. 필드별 점수를 가중치(3, 2, 1, 1)로 곱해 합칩니다. 이름에 있는 문서가 설명에만 있는 문서보다 위로 갑니다.
4. 점수 순으로 `size`개를 반환합니다.

알아둘 점:
- 검색어가 여러 단어면 **OR**입니다. `삼성 무`는 "삼성"이 있거나 "무"가 있는 문서를 모두 찾고, 둘 다 있는 문서의 점수가 더 높아 위로 올라옵니다. 그래서 `삼성 미니 프라이팬`도 결과에 나옵니다. 모든 단어를 요구하려면 `operator: and`로 바꿉니다.
- `track_total_hits: true`는 전체 건수를 정확히 세기 위한 설정입니다. 기본값은 10,000건까지만 정확합니다.
- 검색 로그는 **응답 이후 비동기**로 저장합니다. 로그 저장이 실패해도 검색은 영향받지 않습니다.
- 파라미터 검증: 빈 검색어, `size`가 1~100을 벗어나면 400을 반환합니다.

---

## 6. 동작 흐름 3: 자동완성

`GET /api/search/autocomplete?q=삼성 무` -> `SearchService.autocomplete()`

### 6-1. 원리: edge_ngram
색인할 때 각 단어를 **앞에서부터 잘라** 모두 저장합니다.

| 상품명 | `autocomplete_index`가 만드는 term |
|---|---|
| `삼성 무선 노트북 T142` | `삼`, `삼성`, `무`, `무선`, `노`, `노트`, `노트북`, `t`, `t1`, `t14`, `t142` |

검색할 때는 쪼개기만 합니다(`autocomplete_search`).
사용자가 `삼성 무`를 입력하면 `삼성`, `무` 두 term이 되고, 둘 다(AND) 색인된 문서만 찾습니다.

```json
GET products/_search
{
  "size": 10,
  "query": {
    "match": {
      "name.autocomplete": { "query": "삼성 무", "operator": "and" }
    }
  }
}
```

### 6-2. 왜 색인용/검색용 분석기를 나누는가
검색어까지 edge_ngram으로 쪼개면 `삼성 무`가 `삼`, `삼성`, `무`가 되어 "삼"으로 시작하는 아무 문서나 걸립니다. 그래서 **색인만** 잘게 쪼갭니다.

### 6-3. 한계
- 한글 입력 중간 상태(`삼ㅅ`처럼 자모만 있는 글자)는 일치하지 않습니다. 자모 분해가 필요하며 이번 범위 밖입니다.
- 단어 **순서는 상관없습니다.** `무 삼성`도 같은 결과가 나옵니다.
- 후보는 "검색어 추천"이 아니라 **실제 상품명**입니다. 이름이 같으면 중복 제거(`distinct`)합니다.
- 자동완성 호출은 검색 로그에 저장하지 않습니다.

테스트 화면에서는 입력 후 **250ms 동안 추가 입력이 없을 때** 호출하고(debounce), 늦게 도착한 오래된 응답은 버립니다.

---

## 7. 동작 흐름 4: 검색 로그와 인기 검색어

[SearchLogService](../src/main/java/com/example/searchengine/searchlog/SearchLogService.java), [SearchLogRepository](../src/main/java/com/example/searchengine/searchlog/SearchLogRepository.java)

- 저장 시 키워드를 `trim` + 소문자로 정규화하고 200자로 자릅니다. (`Air` 와 `air`는 같은 검색어로 집계)
- `@Async`로 별도 스레드에서 저장합니다.
- 인기 검색어는 MSSQL에서 집계합니다. ES가 아니라 RDB가 맞는 작업입니다.

```sql
-- JPQL이 만드는 집계의 의미
SELECT keyword, COUNT(*) FROM search_log
WHERE searched_at >= :from
GROUP BY keyword
ORDER BY COUNT(*) DESC, keyword ASC
```

---

## 8. 한눈에 보는 요약

| 기능 | 사용하는 ES 기능 | 핵심 포인트 |
|---|---|---|
| 전체 색인 | bulk, index 재생성, refresh | 매핑 변경 시 재색인 필요 |
| 검색 | `multi_match` + 필드 boost | OR 기본, 이름 가중치 3 |
| 자동완성 | `edge_ngram` 색인 + `match`(AND) | 색인/검색 분석기 분리 |
| 인기 검색어 | (ES 미사용) MSSQL `GROUP BY` | 검색 로그 비동기 저장 |

## 9. 이 프로젝트에서 의도적으로 제외한 것
페이징, 하이라이팅, 증분 동기화, alias 기반 무중단 재색인, 필터/집계, 동의어 사전. 필요해지면 위 흐름에서 다음 지점에 붙입니다.

| 기능 | 붙이는 위치 |
|---|---|
| 페이징 | `NativeQuery`에 `from`(또는 `PageRequest`) 추가 |
| 하이라이팅 | `NativeQuery`에 highlight 설정 추가 |
| 필터/집계 | `bool.filter` + `aggregations` |
| 동의어 | `product-settings.json`에 `synonym` 필터 추가 후 재색인 |
| 증분 동기화 | 상품 변경 시 해당 문서만 `save`/`delete` (또는 `updatedAt` 기준 배치) |
| 무중단 재색인 | 새 인덱스에 색인 후 alias 교체 |

## 10. 직접 확인해 보기 (Kibana Dev Tools: http://localhost:5601)

```json
// 1) 분석 결과 확인: 검색이 이상하면 가장 먼저
POST products/_analyze
{ "analyzer": "korean", "text": "삼성 무선이어폰" }

// 2) 자동완성 색인 term 확인
POST products/_analyze
{ "analyzer": "autocomplete_index", "text": "삼성 무선" }

// 3) 점수가 어떻게 계산됐는지 확인
GET products/_search
{
  "size": 1,
  "explain": true,
  "query": { "multi_match": { "query": "이어폰", "fields": ["name^3", "description"] } }
}
```
