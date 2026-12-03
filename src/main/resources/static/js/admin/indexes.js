(function () {
    const A = window.Admin;
    const $msg = document.getElementById('msg');
    const $pick = document.getElementById('pick');
    const $json = document.getElementById('json');
    const $formView = document.getElementById('formView');
    const $jsonView = document.getElementById('jsonView');
    const $optRows = document.getElementById('optRows');
    const $fieldRows = document.getElementById('fieldRows');
    const $source = document.getElementById('fSource');
    let sourceTypes = [];
    let jsonMode = false;

    const TYPES = ['text', 'keyword', 'long', 'integer', 'double', 'boolean', 'date'];
    const ROLES = ['none', 'title', 'subtitle', 'body', 'price', 'tag', 'date', 'image'];
    const ROLE_KO = { none: '없음', title: 'title 제목', subtitle: 'subtitle 보조', body: 'body 본문', price: 'price 숫자', tag: 'tag 분류', date: 'date 날짜', image: 'image 이미지' };
    const JDBC_KEYS = ['url', 'username', 'passwordEnv', 'table', 'keyColumn', 'updatedColumn', 'deletedColumn', 'syncIntervalSeconds'];
    const SOURCE_HELP = {
        'jdbc': 'DB 테이블을 읽습니다 (MSSQL, MySQL, PostgreSQL). passwordEnv에는 비밀번호가 아니라 비밀번호를 담은 환경변수 이름을 적습니다. updatedColumn을 지정하면 증분 동기화를 쓸 수 있습니다. 필드와 컬럼 이름이 다르면 "map.필드명" 옵션에 컬럼명을 적습니다.',
        'product-jpa': '내장 샘플(상품 테이블)입니다. 옵션이 없습니다.',
        'demo-articles': '내장 샘플(기술 문서 300건)입니다. 옵션이 없습니다.'
    };

    function note(text, isError) {
        $msg.replaceChildren(A.el('p', isError ? 'error' : 'muted', text));
    }

    function input(type, value, extra) {
        const i = document.createElement('input');
        i.type = type;
        if (type === 'checkbox') i.checked = !!value; else i.value = value == null ? '' : value;
        if (extra) Object.assign(i, extra);
        return i;
    }

    function select(options, value, labels) {
        const s = document.createElement('select');
        options.forEach(function (o) {
            const op = document.createElement('option');
            op.value = o;
            op.textContent = labels ? labels[o] : o;
            s.appendChild(op);
        });
        s.value = value;
        return s;
    }

    function removeBtn(row) {
        const b = A.el('button', null, '삭제');
        b.type = 'button';
        b.addEventListener('click', function () { row.remove(); });
        return b;
    }

    // ---------- 폼 <-> 정의 ----------
    function addOptRow(key, value) {
        const tr = A.el('tr');
        const k = input('text', key, { placeholder: '예: url' });
        k.setAttribute('list', 'optKeys');
        tr.appendChild(A.el('td')).appendChild(k);
        tr.appendChild(A.el('td')).appendChild(input('text', value, { placeholder: '값' }));
        tr.appendChild(A.el('td')).appendChild(removeBtn(tr));
        $optRows.appendChild(tr);
    }

    function addFieldRow(f) {
        f = f || { name: '', type: 'text', analyzer: 'korean', boost: 1, searchable: true, autocomplete: false, keyword: false, role: 'none' };
        const tr = A.el('tr');
        tr.appendChild(A.el('td')).appendChild(input('text', f.name, { placeholder: 'title' }));
        tr.appendChild(A.el('td')).appendChild(select(TYPES, f.type));
        tr.appendChild(A.el('td')).appendChild(input('text', f.analyzer || '', { placeholder: 'korean' }));
        tr.appendChild(A.el('td')).appendChild(input('number', f.boost == null ? 1 : f.boost, { min: 0, max: 20, step: 0.5 }));
        const c1 = A.el('td', 'c'); c1.appendChild(input('checkbox', f.searchable)); tr.appendChild(c1);
        const c2 = A.el('td', 'c'); c2.appendChild(input('checkbox', f.autocomplete)); tr.appendChild(c2);
        const c3 = A.el('td', 'c'); c3.appendChild(input('checkbox', f.keyword)); tr.appendChild(c3);
        tr.appendChild(A.el('td')).appendChild(select(ROLES, f.role || 'none', ROLE_KO));
        tr.appendChild(A.el('td')).appendChild(removeBtn(tr));
        $fieldRows.appendChild(tr);
    }

    function showSourceHelp() {
        document.getElementById('sourceHelp').textContent = SOURCE_HELP[$source.value] || '';
    }

    function defToForm(def) {
        document.getElementById('fName').value = def.name || '';
        document.getElementById('fLabel').value = def.label || '';
        document.getElementById('fEs').value = def.esIndex || '';
        $source.replaceChildren();
        const types = sourceTypes.indexOf(def.sourceType) < 0 && def.sourceType ? sourceTypes.concat([def.sourceType]) : sourceTypes;
        types.forEach(function (t) {
            const o = document.createElement('option');
            o.value = t;
            o.textContent = t;
            $source.appendChild(o);
        });
        $source.value = def.sourceType || types[0];
        document.getElementById('fDefault').checked = !!def.defaultIndex;
        $optRows.replaceChildren();
        Object.keys(def.sourceOptions || {}).forEach(function (k) { addOptRow(k, def.sourceOptions[k]); });
        $fieldRows.replaceChildren();
        (def.fields || []).forEach(addFieldRow);
        showSourceHelp();
    }

    function formToDef() {
        const options = {};
        Array.from($optRows.children).forEach(function (tr) {
            const ins = tr.querySelectorAll('input');
            const k = ins[0].value.trim();
            if (k) options[k] = ins[1].value;
        });
        const fields = Array.from($fieldRows.children).map(function (tr) {
            const ins = tr.querySelectorAll('input');
            const sels = tr.querySelectorAll('select');
            return {
                name: ins[0].value.trim(),
                type: sels[0].value,
                analyzer: ins[1].value.trim() || null,
                boost: Number(ins[2].value),
                searchable: ins[3].checked,
                autocomplete: ins[4].checked,
                keyword: ins[5].checked,
                role: sels[1].value
            };
        });
        return {
            name: document.getElementById('fName').value.trim(),
            label: document.getElementById('fLabel').value.trim(),
            esIndex: document.getElementById('fEs').value.trim(),
            sourceType: $source.value,
            sourceOptions: options,
            defaultIndex: document.getElementById('fDefault').checked,
            fields: fields
        };
    }

    /** 현재 편집 중인 정의. JSON 모드면 JSON을, 아니면 폼을 읽는다. */
    function currentDef() {
        return jsonMode ? JSON.parse($json.value) : formToDef();
    }

    function setMode(json) {
        if (json === jsonMode) return;
        try {
            if (json) {
                $json.value = JSON.stringify(formToDef(), null, 2);
            } else {
                defToForm(JSON.parse($json.value));
            }
        } catch (e) { note('JSON 형식이 올바르지 않아 폼으로 바꿀 수 없습니다: ' + e.message, true); return; }
        jsonMode = json;
        $formView.hidden = json;
        $jsonView.hidden = !json;
        document.getElementById('modeForm').setAttribute('aria-pressed', String(!json));
        document.getElementById('modeJson').setAttribute('aria-pressed', String(json));
    }

    function show(def) {
        defToForm(def);
        $json.value = JSON.stringify(def, null, 2);
        loadSyncState(def.name);
    }

    // ---------- 목록/상태 ----------
    async function loadList(selectName) {
        const list = await A.getJson('/api/admin/indexes');
        $pick.replaceChildren();
        list.forEach(function (d) {
            const o = A.el('option', null, (d.label || d.name) + ' (' + d.name + ')' + (d.defaultIndex ? ' · 기본' : ''));
            o.value = d.name;
            $pick.appendChild(o);
        });
        if (!list.length) {
            showBlank();
            return;
        }
        const cur = selectName || A.currentIndex() || list[0].name;
        $pick.value = list.some(function (d) { return d.name === cur; }) ? cur : list[0].name;
        show(list.find(function (d) { return d.name === $pick.value; }));
    }

    function blankDef() {
        return {
            name: '', label: '', esIndex: '', sourceType: 'jdbc', sourceOptions: {}, defaultIndex: false,
            fields: [
                { name: 'title', type: 'text', analyzer: 'korean', boost: 3, searchable: true, autocomplete: true, keyword: false, role: 'title' },
                { name: 'body', type: 'text', analyzer: 'korean', boost: 1, searchable: true, autocomplete: false, keyword: false, role: 'body' }
            ]
        };
    }

    function showBlank() {
        defToForm(blankDef());
        $json.value = JSON.stringify(blankDef(), null, 2);
        document.getElementById('syncState').textContent = '';
    }

    async function loadSyncState(name) {
        const el = document.getElementById('syncState');
        try {
            const s = await A.getJson('/api/admin/indexes/' + encodeURIComponent(name) + '/sync-state');
            if (!s.lastRunAt) { el.textContent = '아직 색인한 기록이 없습니다.'; return; }
            el.textContent = '마지막 실행: ' + A.fmtDateTime(s.lastRunAt) + ' · '
                + (s.lastMode === 'FULL' ? '전체 색인' : '증분') + ' · ' + (s.lastOk ? '성공' : '실패')
                + ' · ' + (s.lastMessage || '') + (s.cursor ? ' · 기준값 ' + s.cursor : '') + (s.running ? ' · 실행 중' : '');
        } catch (e) { el.textContent = ''; }
    }

    // ---------- 이벤트 ----------
    const dl = document.createElement('datalist');
    dl.id = 'optKeys';
    JDBC_KEYS.concat(['map.']).forEach(function (k) { const o = document.createElement('option'); o.value = k; dl.appendChild(o); });
    document.body.appendChild(dl);

    $source.addEventListener('change', showSourceHelp);
    $pick.addEventListener('change', async function () {
        show(await A.getJson('/api/admin/indexes/' + encodeURIComponent($pick.value)));
    });
    document.getElementById('modeForm').addEventListener('click', function () { setMode(false); });
    document.getElementById('modeJson').addEventListener('click', function () { setMode(true); });
    document.getElementById('addOpt').addEventListener('click', function () { addOptRow('', ''); });
    document.getElementById('addField').addEventListener('click', function () { addFieldRow(); });
    document.getElementById('fillJdbc').addEventListener('click', function () {
        const have = Array.from($optRows.querySelectorAll('tr td:first-child input')).map(function (i) { return i.value.trim(); });
        JDBC_KEYS.forEach(function (k) { if (have.indexOf(k) < 0) addOptRow(k, ''); });
        $source.value = 'jdbc';
        showSourceHelp();
    });

    document.getElementById('newBtn').addEventListener('click', function () {
        setMode(false);
        showBlank();
        note('새 정의입니다. 이름과 소스 옵션을 채우고 저장하세요.');
    });

    function parseCurrent() {
        try { return currentDef(); } catch (e) { note('JSON 형식이 올바르지 않습니다: ' + e.message, true); return null; }
    }

    document.getElementById('saveBtn').addEventListener('click', async function () {
        const def = parseCurrent();
        if (!def) return;
        try {
            const saved = await A.getJson('/api/admin/indexes/' + encodeURIComponent(def.name), {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(def)
            });
            note('저장했습니다: ' + saved.name + '. 반영하려면 "전체 색인"을 실행하세요.');
            await loadList(saved.name);
        } catch (e) { note('저장 실패: ' + e.message, true); }
    });

    document.getElementById('testBtn').addEventListener('click', async function () {
        const def = parseCurrent();
        if (!def) return;
        note('연결 확인 중...');
        try {
            const r = await A.getJson('/api/admin/indexes/test-source', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(def)
            });
            const box = A.el('div');
            box.appendChild(A.el('p', 'muted', '연결 성공. 원본 ' + A.fmtNumber(r.count) + '건. 샘플:'));
            const pre = A.el('pre', null, JSON.stringify(r.sample, null, 2));
            pre.style.overflow = 'auto';
            pre.style.fontSize = '12px';
            box.appendChild(pre);
            $msg.replaceChildren(box);
        } catch (e) { note('연결 실패: ' + e.message, true); }
    });

    document.getElementById('reindexBtn').addEventListener('click', async function () {
        if (!window.confirm('"' + $pick.value + '" 인덱스를 삭제 후 원본 데이터로 다시 만듭니다. 계속할까요?')) return;
        note('색인 중...');
        try {
            const r = await A.getJson('/api/admin/indexes/' + encodeURIComponent($pick.value) + '/reindex', { method: 'POST' });
            note('색인 완료: ' + A.fmtNumber(r.indexed) + '건 (' + r.tookMs + 'ms)');
        } catch (e) { note('색인 실패: ' + e.message, true); }
        loadSyncState($pick.value);
    });

    document.getElementById('syncBtn').addEventListener('click', async function () {
        note('동기화 중...');
        try {
            const r = await A.getJson('/api/admin/indexes/' + encodeURIComponent($pick.value) + '/sync', { method: 'POST' });
            note('동기화 완료: 수정 ' + A.fmtNumber(r.upserted) + '건, 삭제 ' + A.fmtNumber(r.deleted) + '건 (' + r.tookMs + 'ms)');
        } catch (e) { note('동기화 실패: ' + e.message, true); }
        loadSyncState($pick.value);
    });

    document.getElementById('deleteBtn').addEventListener('click', async function () {
        if (!$pick.value) return;
        if (!window.confirm('"' + $pick.value + '" 정의를 삭제합니다. ES 인덱스는 삭제되지 않습니다. 계속할까요?')) return;
        try {
            await A.getJson('/api/admin/indexes/' + encodeURIComponent($pick.value), { method: 'DELETE' }).catch(function (e) {
                // 본문이 없는 200 응답은 JSON 파싱에서 실패하므로 상태 오류만 구분한다.
                if (/^HTTP \d+/.test(e.message) && !/^HTTP 2/.test(e.message)) throw e;
            });
            note('삭제했습니다.');
            await loadList();
        } catch (e) { note('삭제 실패: ' + e.message, true); }
    });

    (async function () {
        try {
            sourceTypes = await A.getJson('/api/admin/indexes/source-types');
            await loadList();
        } catch (e) { A.showError($msg, '정의를 불러오지 못했습니다: ' + e.message); }
    })();
})();
