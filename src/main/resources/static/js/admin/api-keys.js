(function () {
    const A = window.Admin;
    const $msg = document.getElementById('msg');
    const $created = document.getElementById('created');
    const $rows = document.getElementById('rows');
    const $requiredBtn = document.getElementById('requiredBtn');
    const $requiredHint = document.getElementById('requiredHint');
    let required = false;
    let defs = [];

    function note(text, isError) {
        $msg.replaceChildren(A.el('p', isError ? 'error' : 'muted', text));
    }

    function send(url, method, body) {
        return A.getJson(url, {
            method: method,
            headers: { 'Content-Type': 'application/json' },
            body: body === undefined ? undefined : JSON.stringify(body)
        });
    }

    function checkedIndexes() {
        return Array.from(document.querySelectorAll('#indexChecks input:checked')).map(function (i) { return i.value; });
    }

    async function loadSetting() {
        const s = await A.getJson('/api/admin/api-keys/settings');
        required = s.required;
        $requiredBtn.textContent = required ? '키 필수: 켜짐 (끄기)' : '키 필수: 꺼짐 (켜기)';
        $requiredBtn.className = required ? 'primary' : '';
        $requiredHint.textContent = required ? '검색 API는 유효한 키가 있어야 호출됩니다.' : '현재 검색 API는 공개 상태입니다. (활성 키 ' + s.activeKeys + '개)';
    }

    $requiredBtn.addEventListener('click', async function () {
        if (!required && !window.confirm('검색 API 키를 필수로 켭니다. 키 없이 호출하는 클라이언트(이 서버의 검색 화면 포함)는 실패합니다. 계속할까요?')) return;
        try {
            await send('/api/admin/api-keys/settings', 'PUT', { required: !required });
            await loadSetting();
            note(required ? '검색 API 키를 필수로 켰습니다.' : '검색 API를 공개로 되돌렸습니다.');
        } catch (e) { note('변경 실패: ' + e.message, true); }
    });

    function btn(label, fn) {
        const b = A.el('button', null, label);
        b.type = 'button';
        b.addEventListener('click', fn);
        return b;
    }

    async function loadKeys() {
        const list = await A.getJson('/api/admin/api-keys');
        $rows.replaceChildren();
        if (!list.length) {
            const tr = A.el('tr');
            const td = A.el('td', 'muted', '발급된 키가 없습니다. 위에서 첫 키를 발급하세요.');
            td.colSpan = 7;
            tr.appendChild(td);
            $rows.appendChild(tr);
            return;
        }
        list.forEach(function (k) {
            const tr = A.el('tr');
            tr.appendChild(A.el('td', null, k.name));
            const keyTd = A.el('td');
            keyTd.appendChild(A.el('code', null, k.keyPrefix + '…'));
            tr.appendChild(keyTd);
            tr.appendChild(A.el('td', null, k.allowedIndexes.length ? k.allowedIndexes.join(', ') : '전체'));
            tr.appendChild(A.el('td', 'muted', k.lastUsedAt ? A.fmtDateTime(k.lastUsedAt) : '사용 기록 없음'));
            tr.appendChild(A.el('td', null, k.expiresOn || '무기한'));
            const st = A.el('td');
            st.appendChild(A.el('span', 'badge ' + (k.expired ? 'bad' : (k.enabled ? 'ok' : 'warn')), k.expired ? '만료됨' : (k.enabled ? '사용 중' : '꺼짐')));
            tr.appendChild(st);
            const act = A.el('td');
            act.appendChild(btn(k.enabled ? '끄기' : '켜기', async function () {
                try {
                    await send('/api/admin/api-keys/' + k.id, 'PUT', { name: k.name, enabled: !k.enabled, allowedIndexes: k.allowedIndexes, expiresOn: k.expiresOn });
                    await refresh();
                } catch (e) { note('변경 실패: ' + e.message, true); }
            }));
            act.appendChild(document.createTextNode(' '));
            act.appendChild(btn('삭제', async function () {
                if (!window.confirm('"' + k.name + '" 키를 삭제합니다. 이 키를 쓰는 클라이언트는 즉시 호출에 실패합니다. 계속할까요?')) return;
                try {
                    await send('/api/admin/api-keys/' + k.id, 'DELETE');
                    await refresh();
                } catch (e) { note('삭제 실패: ' + e.message, true); }
            }));
            tr.appendChild(act);
            $rows.appendChild(tr);
        });
    }

    async function loadIndexChoices() {
        defs = await A.getJson('/api/admin/indexes');
        const box = document.getElementById('indexChecks');
        box.replaceChildren();
        defs.forEach(function (d) {
            const label = A.el('label', null, '');
            label.style.flexDirection = 'row';
            label.style.alignItems = 'center';
            label.style.gap = '6px';
            const cb = document.createElement('input');
            cb.type = 'checkbox';
            cb.value = d.name;
            label.appendChild(cb);
            label.appendChild(document.createTextNode((d.label || d.name) + ' (' + d.name + ')'));
            box.appendChild(label);
        });
    }

    document.getElementById('createBtn').addEventListener('click', async function () {
        const expires = document.getElementById('expires').value.trim();
        if (expires && !/^\d{4}-\d{2}-\d{2}$/.test(expires)) { note('만료일은 2027-12-31 형식으로 입력하세요.', true); return; }
        try {
            const r = await send('/api/admin/api-keys', 'POST', {
                name: document.getElementById('name').value,
                allowedIndexes: checkedIndexes(),
                expiresOn: expires || null
            });
            showCreated(r.apiKey, r.key.name);
            document.getElementById('name').value = '';
            await refresh();
        } catch (e) { note('발급 실패: ' + e.message, true); }
    });

    function showCreated(plain, name) {
        $created.hidden = false;
        $created.replaceChildren();
        $created.appendChild(A.el('h2', null, '"' + name + '" 키가 발급되었습니다'));
        $created.appendChild(A.el('p', 'muted', '이 키는 지금만 확인할 수 있습니다. 안전한 곳에 복사해 두세요. 분실하면 새로 발급해야 합니다.'));
        const code = A.el('code', null, plain);
        code.style.cssText = 'display:block;padding:12px;font-size:14px;word-break:break-all;user-select:all';
        $created.appendChild(code);
        const copy = btn('복사', async function () {
            try { await navigator.clipboard.writeText(plain); copy.textContent = '복사됨'; } catch (e) { copy.textContent = '직접 선택해 복사하세요'; }
        });
        copy.style.marginTop = '10px';
        $created.appendChild(copy);
    }

    async function refresh() {
        await Promise.all([loadSetting(), loadKeys()]);
    }

    (async function () {
        try {
            await loadIndexChoices();
            await refresh();
        } catch (e) { A.showError($msg, '불러오지 못했습니다: ' + e.message); }
    })();
})();
