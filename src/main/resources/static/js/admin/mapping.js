(function () {
    const A = window.Admin;
    const $msg = document.getElementById('msg');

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
        'name': '상품명',
        'name.autocomplete': '상품명 자동완성',
        'description': '상품 설명',
        'brand': '브랜드',
        'brand.keyword': '브랜드 keyword',
        'category': '카테고리',
        'id': '문서 ID',
        '_class': 'Spring Data 내부 필드',
        '_class.keyword': 'Spring Data 내부 keyword',
        'price': '가격'
    };
    const ANALYZER_KO = {
        'korean': '한국어 분석기 (nori)',
        'autocomplete_index': '자동완성 색인',
        'autocomplete_search': '자동완성 검색'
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

    function putJson(url, body) {
        return A.getJson(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });
    }

    function fillSearch(p) {
        // 인덱스 정의의 검색 대상 필드마다 가중치 입력칸을 만든다.
        const box = document.getElementById('boostInputs');
        box.replaceChildren();
        Object.keys(p.boosts).forEach(function (field) {
            const label = A.el('label', null, field + ' 가중치');
            const input = document.createElement('input');
            input.type = 'number';
            input.min = '0';
            input.max = '20';
            input.step = '0.5';
            input.dataset.field = field;
            input.value = p.boosts[field];
            label.appendChild(input);
            box.appendChild(label);
        });
        document.getElementById('operator').value = p.operator;
        document.getElementById('mmType').value = p.multiMatchType;
        document.getElementById('msm').value = p.minimumShouldMatch || '';
        document.getElementById('fuzz').value = p.fuzziness;
        document.getElementById('defSize').value = p.defaultSize;
    }

    function readSearch() {
        return {
            boosts: Object.fromEntries(Array.from(document.querySelectorAll('#boostInputs input')).map(function (i) {
                return [i.dataset.field, Number(i.value)];
            })),
            operator: document.getElementById('operator').value,
            multiMatchType: document.getElementById('mmType').value,
            minimumShouldMatch: document.getElementById('msm').value,
            fuzziness: document.getElementById('fuzz').value,
            defaultSize: Number(document.getElementById('defSize').value)
        };
    }

    function fillIndex(c) {
        document.getElementById('noriMode').value = c.noriDecompoundMode;
        document.getElementById('minGram').value = c.minGram;
        document.getElementById('maxGram').value = c.maxGram;
        document.getElementById('shards').value = c.shards;
        document.getElementById('replicas').value = c.replicas;
        document.getElementById('settingsJson').value = c.settingsJson;
        document.getElementById('mappingsJson').value = c.mappingsJson;
    }

    function readIndex() {
        return {
            settingsJson: document.getElementById('settingsJson').value,
            mappingsJson: document.getElementById('mappingsJson').value,
            noriDecompoundMode: document.getElementById('noriMode').value,
            minGram: Number(document.getElementById('minGram').value),
            maxGram: Number(document.getElementById('maxGram').value),
            shards: Number(document.getElementById('shards').value),
            replicas: Number(document.getElementById('replicas').value)
        };
    }

    async function loadLiveMapping() {
        const r = await A.getJson('/api/admin/mapping');
        const m = JSON.parse(r.mappingJson);
        const s = JSON.parse(r.settingsJson);
        const mappings = (m[r.index] || {}).mappings || {};
        const settings = ((s[r.index] || {}).settings || {}).index || {};

        const body = document.getElementById('fieldBody');
        body.replaceChildren();
        flatten(mappings.properties, '', []).forEach(function (f) {
            const tr = A.el('tr');
            tr.appendChild(cell(f.name));
            tr.appendChild(cell(TYPE_KO[f.type] || f.type));
            tr.appendChild(cell(f.analyzer ? f.analyzer + (f.searchAnalyzer ? ' / 검색시: ' + f.searchAnalyzer : '') : '-'));
            tr.appendChild(cell((!A.currentIndex() || A.currentIndex() === 'products') ? (FIELD_KO[f.name] || '') : ''));
            body.appendChild(tr);
        });

        const box = document.getElementById('analyzers');
        box.replaceChildren();
        const an = (settings.analysis || {}).analyzer || {};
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
    }

    async function load() {
        $msg.replaceChildren();
        try {
            fillSearch(await A.getJson('/api/admin/config/search'));
            fillIndex(await A.getJson('/api/admin/config/index'));
            await loadLiveMapping();
        } catch (e) {
            A.showError($msg, '조회 실패: ' + e.message);
        }
    }

    document.getElementById('saveSearch').addEventListener('click', async function () {
        $msg.replaceChildren();
        try {
            fillSearch(await putJson('/api/admin/config/search', readSearch()));
            $msg.appendChild(A.el('p', 'muted', '검색 프로파일을 저장했습니다. 바로 검색에 반영됩니다.'));
        } catch (e) {
            A.showError($msg, '저장 실패: ' + e.message);
        }
    });

    async function saveIndex(applyForm) {
        $msg.replaceChildren();
        try {
            fillIndex(await putJson('/api/admin/config/index?applyForm=' + applyForm, readIndex()));
            $msg.appendChild(A.el('p', 'muted',
                '색인 프로파일을 저장했습니다. ES에 반영하려면 전체 재색인을 실행하세요.'));
        } catch (e) {
            A.showError($msg, '저장 실패: ' + e.message);
        }
    }

    document.getElementById('saveIndexForm').addEventListener('click', function () { saveIndex(true); });
    document.getElementById('saveIndexJson').addEventListener('click', function () { saveIndex(false); });

    document.getElementById('reindexBtn').addEventListener('click', async function () {
        if (!window.confirm('선택한 인덱스를 삭제 후 저장된 색인 설정으로 다시 만듭니다. 계속할까요?')) return;
        $msg.replaceChildren();
        const btn = document.getElementById('reindexBtn');
        btn.disabled = true;
        try {
            const r = await A.getJson('/api/admin/indexes/' + encodeURIComponent(A.currentIndex() || 'products') + '/reindex', { method: 'POST' });
            $msg.appendChild(A.el('p', 'muted',
                '재색인 완료: ' + A.fmtNumber(r.indexed) + '건, ' + A.fmtNumber(r.tookMs) + 'ms'));
            await loadLiveMapping();
        } catch (e) {
            A.showError($msg, '재색인 실패: ' + e.message);
        } finally {
            btn.disabled = false;
        }
    });

    load();
})();
