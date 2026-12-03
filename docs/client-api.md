# 클라이언트 연동 가이드

검색 서버를 다른 사이트/앱에서 쓰는 방법. 두 가지: 임베드 위젯(스크립트 한 줄), REST API 직접 호출.

## 사전 준비 (서버 쪽)
1. 검색 서버를 띄우고 인덱스 정의 등록 → 전체 색인 (`docs/deploy.md`).
2. 브라우저(다른 사이트의 JS)에서 호출하려면 그 사이트의 출처를 허용한다.
   `SEARCH_CORS_ALLOWED_ORIGINS=https://shop.example.com,https://m.example.com` (쉼표 구분). 비우면 다른 출처의 브라우저 호출은 막힌다. 서버끼리 호출(백엔드 → 검색 서버)에는 필요 없다.
3. 공개하지 않으려면 `/admin/api-keys` 에서 키를 발급하고 "검색 API 키 필수"를 켠다. 키는 허용 인덱스를 제한해서 발급한다.
4. 검색 서버는 반드시 HTTPS 뒤에 둔다(리버스 프록시).

## 임베드 위젯

```html
<div id="search"></div>
<script src="https://검색서버/widget.js"
        data-index="products"
        data-target="#search"
        data-api-key="sk_..."
        data-link="/product/{id}"></script>
```

| 속성 | 설명 |
|---|---|
| `data-index` | 인덱스 이름. 생략하면 서버 기본 인덱스 |
| `data-target` | 위젯을 넣을 요소의 CSS 선택자. 생략하면 스크립트 바로 뒤 |
| `data-api-key` | 검색 API 키 (서버가 키를 요구할 때) |
| `data-link` | 결과 클릭 시 이동할 주소. `{id}`, `{필드명}` 치환. 생략하면 이동하지 않음 |
| `data-placeholder` | 검색창 안내 문구 |
| `data-size` | 한 번에 보여줄 개수 (기본 10, 더보기 버튼으로 다음 페이지) |

- 위젯은 Shadow DOM 안에서 렌더링되어 사이트 CSS와 서로 영향을 주지 않는다.
- 결과를 클릭하면 위젯 요소에서 `search-select` 이벤트(`event.detail` = 문서)가 발생한다. 직접 처리하려면:
  ```js
  document.querySelector('#search').addEventListener('search-select', e => console.log(e.detail));
  ```
- 코드로 넣기: `SearchWidget.mount(element, { index, apiKey, link, placeholder, size })`.
- **`data-api-key` 는 페이지 소스에 그대로 보인다.** 해당 인덱스만 허용한 키를 쓰고, 노출되면 `/admin/api-keys` 에서 끄거나 삭제한다.

## REST API
인증이 필요하면 `X-API-Key: 키` (또는 `Authorization: Bearer 키`) 헤더. 전체 명세는 `/swagger-ui.html`.

| 요청 | 설명 |
|---|---|
| `GET /api/indexes` | 인덱스 목록 |
| `GET /api/indexes/{name}/search?q=&page=&size=&f.{필드}=값` | 검색 |
| `GET /api/indexes/{name}/search/autocomplete?q=&size=` | 자동완성 |
| `GET /api/indexes/{name}/search/popular?days=&size=` | 인기 검색어 |

`/api/search...` 는 `{name}` 없이 기본 인덱스를 쓰는 호환 경로.

검색 응답:
```json
{
  "index": "products", "query": "이어폰", "total": 799, "tookMs": 12, "page": 1, "size": 20,
  "roles": {"title": "name", "subtitle": "brand", "price": "price", "tag": "category", "body": "description"},
  "items": [{"id": "16224", "name": "...", "_highlight": {"name": ["삼성 <mark>이어폰</mark>"]}}],
  "facets": [{"field": "category", "buckets": [{"value": "음향", "count": 561}]}]
}
```
- `roles`: 어떤 필드가 제목/가격 등인지. 화면을 직접 만들 때 이 값으로 필드를 찾는다.
- `_highlight`: `<mark>` 외의 HTML은 이스케이프되어 있다. `innerHTML`로 넣지 말고 `<mark>` 구간만 나눠 텍스트로 넣는 것을 권장.
- 필터: `f.category=음향&f.category=가전` 같은 필드는 OR, 다른 필드끼리는 AND. 쓸 수 있는 필드와 값은 응답의 `facets` 참고.
- 페이지는 `from+size` 가 10,000 을 넘으면 400.
- 2페이지 이후와 필터 적용 검색은 검색 로그(인기 검색어)에 집계되지 않는다.

예 (서버 → 서버):
```bash
curl -H "X-API-Key: sk_..." "https://검색서버/api/indexes/products/search?q=무선%20이어폰&size=10"
```
