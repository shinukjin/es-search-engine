(function () {
    const A = window.Admin;

    const TYPE_KO = {
        text: 'text (분석되는 문장 검색용)',
        keyword: 'keyword (통째로 일치/집계용)',
        long: 'long (정수)',
        integer: 'integer (정수)',
        double: 'double (실수)',
        date: 'date (날짜)',
        boolean: 'boolean'
    };
    const FIELD_KO = {
        'name': '상품명. 한글 형태소 분석 후 검색 (가중치 x3)',
        'name.autocomplete': '상품명 자동완성용. 글자를 앞에서부터 잘라(edge n-gram) 저장',
        'description': '상품 설명. 한글 형태소 분석 후 검색',
        'brand': '브랜드. 형태소 분석 검색 (가중치 x2)',
        'brand.keyword': '브랜드 원문 그대로. 통계(집계)용',
        'category': '카테고리. 분석 없이 통째로 저장, 필터/통계용',
        'id': '문서 ID (MSSQL 상품 ID와 동일)',
        '_class': 'Spring Data가 자동 추가하는 내부 필드 (검색과 무관)',
        '_class.keyword': 'Spring Data 내부 필드의 keyword 하위 필드 (검색과 무관)',
        'price': '가격(원). 범위 조회/통계용'
    };
    const ANALYZER_KO = {
        'korean': '한국어 분석기: 형태소로 나누고(nori_tokenizer, mixed), 한자/읽기 변환 후 소문자화',
        'autocomplete_index': '자동완성 색인용: 공백 단위로 나눈 뒤 1~20글자 접두어를 생성',
        'autocomplete_search': '자동완성 검색용: 공백 단위로 나누고 소문자화만 수행'
    };

    function flatten(props, prefix, out) {
        Object.keys(props || {}).forEach(function (k) {
            const p = props[k];
            const name = prefix ? prefix + '.' + k : k;
            out.push({ name: name, type: p.type || 'object', analyzer: p.analyzer, searchAnalyzer: p.search_analyzer });
            if (p.fields) flatten(p.fields, name, out);
            if (p.properties) flatten(p.properties, name, out);
        });
        return out;
    }

    function cell(text) { return A.el('td', null, text); }

    async function load() {
        const msg = document.getElementById('msg');
        try {
            const r = await A.getJson('/api/admin/mapping');
            const m = JSON.parse(r.mappingJson);
            const s = JSON.parse(r.settingsJson);
            const mappings = (m[r.index] || {}).mappings || {};
            const settings = ((s[r.index] || {}).settings || {}).index || {};

            const body = document.getElementById('fieldBody');
            flatten(mappings.properties, '', []).forEach(function (f) {
                const tr = A.el('tr');
                tr.appendChild(cell(f.name));
                tr.appendChild(cell(TYPE_KO[f.type] || f.type));
                tr.appendChild(cell(f.analyzer ? f.analyzer + (f.searchAnalyzer ? ' / 검색시: ' + f.searchAnalyzer : '') : '-'));
                tr.appendChild(cell(FIELD_KO[f.name] || ''));
                body.appendChild(tr);
            });

            const an = (settings.analysis || {}).analyzer || {};
            const box = document.getElementById('analyzers');
            Object.keys(an).forEach(function (name) {
                const a = an[name];
                const div = A.el('div');
                div.style.margin = '8px 0';
                div.appendChild(A.el('strong', null, name));
                div.appendChild(A.el('div', 'sub', ANALYZER_KO[name] || ''));
                div.appendChild(A.el('div', 'muted',
                    '토크나이저: ' + a.tokenizer + ' / 필터: ' + (a.filter || []).join(', ')));
                box.appendChild(div);
            });

            document.getElementById('indexSettings').textContent =
                '샤드 ' + settings.number_of_shards + '개, 복제본 ' + settings.number_of_replicas + '개';
            document.getElementById('raw').textContent =
                JSON.stringify(mappings, null, 2) + '\n\n' + JSON.stringify(settings, null, 2);
        } catch (e) {
            A.showError(msg, '조회 실패: ' + e.message);
        }
    }
    load();
})();
