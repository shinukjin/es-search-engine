# Elasticsearch 입문 가이드 (상품 검색 기준)

> 대상: Spring Boot + MSSQL은 익숙하지만 Elasticsearch(이하 ES)는 처음인 개발자
> 예시는 모두 이 프로젝트의 상품(`Product`) 검색, 예: **"삼성 무선 이어폰"** 기준입니다.

---

## 1. Elasticsearch란? RDB(MSSQL)와 차이

ES는 **글자를 잘게 쪼개 색인해 두고 빠르게 찾아주는 검색 전용 저장소**입니다.
비유: RDB는 **엑셀 장부**, ES는 **책 맨 뒤의 '찾아보기' 페이지**.

| ES | MSSQL | 이 프로젝트에서는 |
|---|---|---|
| index | table | `products` 인덱스 |
| document | row | 상품 1건 (JSON) |
| field | column | `name`, `brand`, `price` ... |
| mapping | schema (DDL) | 필드별 타입/분석기 정의 |
| `_search` (Query DSL) | `SELECT ... WHERE` | 검색 API가 호출 |
| `_id` | PK | 상품 `id` |

| 상황 | 추천 |
|---|---|
| 주문/결제처럼 트랜잭션, JOIN, 무결성이 중요 | **RDB** |
| 단순 조건 조회, 데이터가 적어 `LIKE`로 충분 | **RDB로 충분** |
| 자연어 검색, 형태소 분석, 자동완성, 관련도 정렬 | **ES** |
| 수백만 건 텍스트 검색 + 필터 + 집계 | **ES** |

> 원본(Source of Truth)은 MSSQL, ES는 **검색용 사본**입니다. 대체가 아니라 보완입니다.

---

## 2. 역색인(inverted index)과 검색이 빠른 이유

RDB의 `LIKE '%이어폰%'`는 모든 행을 훑습니다(풀스캔).
ES는 **"단어 → 그 단어가 들어 있는 문서 목록"** 을 미리 만들어 둡니다.

| 문서 ID | name |
|---|---|
| 1 | 삼성 무선 이어폰 |
| 2 | 애플 무선 충전기 |
| 3 | 삼성 유선 이어폰 |

역색인:

| 단어(term) | 문서 ID |
|---|---|
| 삼성 | 1, 3 |
| 무선 | 1, 2 |
| 유선 | 3 |
| 이어폰 | 1, 3 |
| 애플 | 2 |
| 충전기 | 2 |

"삼성 무선 이어폰" 검색:

1. 검색어를 쪼갠다: `삼성`, `무선`, `이어폰`
2. 각 단어 목록을 바로 조회: 삼성→{1,3}, 무선→{1,2}, 이어폰→{1,3}
3. 많이 겹친 문서가 상위: 문서 1(3개) > 문서 3(2개) > 문서 2(1개)

**빠른 이유**: 전체 행을 읽지 않고 "단어 사전 조회"만 하기 때문입니다.

---

## 3. 분석기(analyzer)

텍스트를 검색 가능한 단어(token)로 바꾸는 파이프라인입니다.

| 단계 | 역할 | 예 |
|---|---|---|
| char_filter | 문자 전처리 | HTML 태그 제거 |
| tokenizer | 문장을 token으로 분리 (1개) | `무선이어폰` → `무선`, `이어폰` |
| token filter | token 가공 (여러 개) | 소문자화, 불용어 제거 |

### Nori 한글 형태소 분석

한국어는 띄어쓰기만으로 단어가 나뉘지 않아("무선이어폰") **analysis-nori** 플러그인을 씁니다.

| 구성요소 | 역할 |
|---|---|
| `nori_tokenizer` | 한글 형태소 단위 분리 |
| `decompound_mode: mixed` | 복합어를 **원형 + 분해형 모두** 보존 |
| `nori_readingform` | 한자를 한글 읽기로 변환 (`三星` → `삼성`) |
| `lowercase` | 영문 소문자화 (`Galaxy` → `galaxy`) |

예: `무선이어폰` → mixed 결과는 `무선이어폰`, `무선`, `이어폰` (none은 원형만, discard는 분해형만).

```json
{
  "analysis": {
    "tokenizer": { "nori_mixed": { "type": "nori_tokenizer", "decompound_mode": "mixed" } },
    "analyzer": { "korean": {
      "type": "custom", "tokenizer": "nori_mixed", "filter": ["nori_readingform", "lowercase"]
    } }
  }
}
```

### edge_ngram으로 자동완성

단어를 **앞에서부터 한 글자씩 늘려** 잘라 색인합니다.

| 원본 | 색인되는 token (min_gram=1) |
|---|---|
| `삼성` | `삼`, `삼성` |
| `이어폰` | `이`, `이어`, `이어폰` |

사용자가 `이어`만 입력해도 `이어` token이 이미 색인돼 있어 "이어폰" 상품이 바로 나옵니다.
즉 자동완성은 **앞부분 조각을 미리 다 색인해 둔 것**입니다.

### 색인 시 분석기 ≠ 검색 시 분석기

| 구분 | 설정 | 이유 |
|---|---|---|
| 색인 시 | `analyzer` (edge_ngram 포함) | 앞부분 조각을 모두 저장 |
| 검색 시 | `search_analyzer` (edge_ngram 없음) | 검색어까지 쪼개면 `이`, `이어` 등이 섞여 엉뚱한 결과가 나옴 |

```json
"name": {
  "type": "text",
  "analyzer": "korean",
  "fields": {
    "autocomplete": {
      "type": "text",
      "analyzer": "autocomplete_index",
      "search_analyzer": "autocomplete_search"
    }
  }
}
```

---

## 4. Query DSL 기초

ES 검색은 SQL 대신 **JSON 형태의 Query DSL**로 요청합니다.

**match** : 검색어를 분석한 뒤 일치하는 token으로 검색

```json
{ "query": { "match": { "name": "삼성 무선 이어폰" } } }
```

**multi_match** : 여러 필드 + 가중치. `name^3` = name에서 맞으면 점수 3배.

```json
{ "query": { "multi_match": { "query": "삼성 무선 이어폰", "fields": ["name^3", "brand^2", "description"] } } }
```

**bool** : 조건 조합

| 절 | 의미 | SQL 비유 | 점수 반영 |
|---|---|---|---|
| must | 반드시 일치 | `AND` | O |
| should | 맞으면 가산점 | 선택적 `OR` | O |
| filter | 반드시 일치 (점수 없음, 캐시됨) | `WHERE` | X |
| must_not | 반드시 불일치 | `NOT` | X |

```json
{ "query": { "bool": {
  "must":   [ { "multi_match": { "query": "무선 이어폰", "fields": ["name^3", "description"] } } ],
  "should": [ { "term": { "brand": "삼성" } } ],
  "filter": [ { "term": { "category": "이어폰" } },
              { "range": { "price": { "gte": 50000, "lte": 200000 } } } ]
} } }
```

> 검색어는 `must`, 카테고리/가격 같은 **정확한 조건은 `filter`** 에 넣는 것이 정석입니다.

**term vs match**

| 구분 | term | match |
|---|---|---|
| 검색어 분석 | **안 함** (그대로 비교) | 함 |
| 대상 필드 | `keyword`, 숫자, 날짜 | `text` |
| 용도 | 브랜드/카테고리 정확 일치 | 상품명/설명 검색 |

주의: `text` 필드 `name`에 `term: "삼성 무선 이어폰"`을 쓰면 **거의 안 나옵니다**. 색인된 token은 `삼성`, `무선`처럼 쪼개져 있어 통째 문자열과 일치하지 않기 때문입니다.

---

## 5. 관련도 점수(BM25)

ES는 결과를 **`_score`** 순으로 정렬합니다. 기본 알고리즘 BM25의 직관:

| 요소 | 직관 | 예 |
|---|---|---|
| TF (단어 빈도) | 검색어가 많이 나올수록 ↑ (많아질수록 증가폭은 감소) | 설명에 "이어폰" 3번 > 1번 |
| IDF (희소성) | 전체에서 드문 단어일수록 ↑ | "삼성"(흔함) < "노이즈캔슬링"(드묾) |
| 필드 길이 | 짧은 필드에서 맞을수록 ↑ | 짧은 상품명 일치 > 긴 설명 일치 |

"무선 이어폰" 검색 시 짧은 name에서 두 단어가 모두 맞는 "삼성 무선 이어폰"이 높은 점수를 받고, `name^3` 같은 가중치는 점수에 곱해집니다. (`"explain": true`로 계산 과정 확인 가능)

---

## 6. 클러스터 / 노드 / 샤드 / 레플리카

| 개념 | 설명 | 비유 |
|---|---|---|
| 클러스터 | ES 서버들의 묶음 | 도서관 전체 |
| 노드 | ES 프로세스 1개 | 건물 1동 |
| 샤드(primary) | 인덱스를 쪼갠 조각 (분산 저장/검색 단위) | 책장 구역 |
| 레플리카 | 샤드의 복제본 (장애 대비 + 읽기 분산) | 복사본 책 |

**레플리카는 원본 샤드와 다른 노드에만 배치**됩니다.

상태 색: **green**(primary, replica 모두 배치) / **yellow**(primary 정상, **replica 배치 못함**) / **red**(일부 primary 사용 불가)

**이 프로젝트(single-node)**: 노드가 1대뿐이라 레플리카를 둘 곳이 없습니다.
기본값(`number_of_replicas: 1`)이면 레플리카가 **UNASSIGNED** → **yellow** 로 보일 수 있습니다.
검색/색인은 **정상 동작**하며 고장이 아닙니다. 개발 환경에서는 0으로 두면 green이 됩니다.

```json
PUT products/_settings
{ "index": { "number_of_replicas": 0 } }
```

---

## 7. 색인(indexing) 방식

색인 = 문서를 ES에 저장하며 분석해 역색인을 만드는 일.

| 방식 | 설명 | 사용 시점 |
|---|---|---|
| 단건 색인 | 문서 1건씩 요청 | 상품 1개 등록/수정 |
| bulk | 여러 건을 한 번의 요청으로 | 전체 색인 (예: 1,000건씩) |

수만 건을 단건으로 보내면 네트워크 왕복이 수만 번이라 느려, 전체 색인은 **bulk**를 씁니다.

**전체 재색인(삭제 후 재생성)**

1. 기존 `products` 인덱스 삭제
2. settings + mapping으로 인덱스 새로 생성
3. MSSQL에서 상품을 페이지 단위로 읽어 bulk 색인

**ES는 RDB를 자동 동기화하지 않습니다.**

"MSSQL에 넣으면 ES에도 자동 반영된다"는 **오해**입니다. ES는 MSSQL의 존재를 모르며, **앱이 직접** 읽어서 색인해야 합니다.
그래서 이 프로젝트는 **전체 색인 API**를 호출해야 MSSQL 데이터가 검색에 반영됩니다.

---

## 8. Kibana Dev Tools 실습

http://localhost:5601 → 메뉴 → **Management > Dev Tools**. 왼쪽에 요청을 쓰고 ▶(Ctrl+Enter)로 실행합니다.

**(1) 인덱스 목록/상태 확인** — `health`, `docs.count` 확인
```
GET _cat/indices?v
```
**(2) 분석 결과 확인 (`_analyze`)**
```json
POST products/_analyze
{ "analyzer": "korean", "text": "삼성 Galaxy 무선이어폰" }
```

예상 token: `삼성`, `galaxy`, `무선`, `이어폰` (실제 products 인덱스에서 "삼성 무선이어폰"은 `삼성 | 무선 | 이어폰`으로 분석됨을 확인함)
> 검색이 이상하면 **가장 먼저** `_analyze`로 token이 어떻게 나뉘는지 확인하세요.

**(3) 상품 검색 (multi_match)**

```json
GET products/_search
{
  "query": { "bool": {
    "must": [ { "multi_match": { "query": "삼성 무선 이어폰", "fields": ["name^3", "brand^2", "description"] } } ],
    "filter": [ { "range": { "price": { "lte": 200000 } } } ]
  } },
  "from": 0, "size": 10
}
```

응답에서 `hits.total.value`(건수), `_score`(점수), `_source`(원본 문서)를 봅니다.

**(4) 자동완성** — 사용자가 "삼성 무"까지 입력한 상황 (프로젝트 매핑 기준)

```json
GET products/_search
{ "size": 5, "_source": ["name"],
  "query": { "match": { "name.autocomplete": { "query": "삼성 무", "operator": "and" } } } }
```

---

## 9. 이 프로젝트의 데이터 흐름

```mermaid
flowchart LR
    MSSQL[(MSSQL 상품 테이블)]
    IndexApi[전체 색인 API]
    ES[(Elasticsearch products 인덱스)]
    SearchApi[검색 및 자동완성 API]
    Thymeleaf[Thymeleaf 테스트 화면]
    Kibana[Kibana Dev Tools]

    MSSQL -->|상품 조회| IndexApi
    IndexApi -->|bulk 색인| ES
    Thymeleaf -->|검색어 입력| SearchApi
    SearchApi -->|Query DSL| ES
    ES -->|검색 결과| SearchApi
    SearchApi -->|결과 표시| Thymeleaf
    Kibana -->|직접 조회| ES
```

색인은 **전체 색인 API → ES**, 검색은 **화면 → 검색 API → ES** 방향이며, Kibana는 앱을 거치지 않고 ES를 직접 조회합니다.

---

## 10. 자주 하는 오해 / 주의사항

**1) 실시간이 아니다 (refresh 지연)**
색인 직후 바로 검색되지 않을 수 있습니다. 기본 **약 1초(`refresh_interval: 1s`)** 마다 검색 가능 상태로 반영됩니다(Near Real-Time). 직후 0건이면 1~2초 뒤 다시 시도하세요.

**2) 매핑은 한번 정하면 바꾸기 어렵다**

새 필드 추가는 가능하지만 기존 필드의 타입/분석기 변경은 불가능합니다. 바꾸려면 **인덱스 삭제 후 재생성 + 재색인**이 필요합니다. 그래서 전체 재색인 기능을 둡니다.

**3) text vs keyword**

| 구분 | text | keyword |
|---|---|---|
| 분석 | 분석기로 쪼갬 | 통째로 저장 |
| 검색 | match (단어 단위) | term (정확 일치) |
| 정렬/집계 | 부적합 | 적합 |
| 적합한 필드 | `name`, `description` | `brand`, `category` |

한 필드를 둘 다로 쓰려면 multi-field(`name` + `name.keyword`)를 사용합니다.

**4) 기타**: ES를 원본 DB로 쓰지 말 것(트랜잭션/JOIN 부재), `from + size`는 기본 10,000건까지, 검색이 이상하면 먼저 `_analyze` 확인.

---

## 11. 용어 한 줄 정리

| 용어 | 한 줄 설명 |
|---|---|
| Index / Document / Field | table / row / column 에 해당 |
| Mapping | 필드 타입/분석기 정의 (schema) |
| Inverted Index | 단어 → 문서 목록 구조 |
| Analyzer | 텍스트를 token으로 바꾸는 규칙 묶음 |
| Char filter / Tokenizer / Token filter | 문자 전처리 / 문장 분리 / token 가공 |
| Nori | 한국어 형태소 분석 플러그인 |
| edge_ngram | 단어 앞부분 조각 색인 (자동완성용) |
| Query DSL | JSON 기반 검색 문법 |
| match / term | 분석 후 검색 / 분석 없이 정확 일치 |
| bool | must/should/filter 조건 조합 |
| BM25 | 기본 관련도 점수 알고리즘 |
| Shard / Replica | 인덱스 조각 / 조각의 복제본 |
| Node / Cluster | ES 서버 1개 / 서버 묶음 |
| Bulk | 여러 건 일괄 색인 요청 |
| Reindex | 인덱스를 새로 만들어 다시 색인 |
| Refresh | 색인된 문서를 검색 가능하게 만드는 주기(기본 1초) |
| Kibana | ES 조회/관리용 웹 UI (Dev Tools) |
