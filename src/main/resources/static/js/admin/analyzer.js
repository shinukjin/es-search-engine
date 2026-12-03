(function () {
    const A = window.Admin;
    const $analyzer = document.getElementById('analyzer');
    const $text = document.getElementById('text');
    const $run = document.getElementById('runBtn');
    const $desc = document.getElementById('analyzerDesc');
    const $examples = document.getElementById('examples');
    const $result = document.getElementById('result');
    let analyzers = [];

    function current() {
        return analyzers.find(function (a) { return a.name === $analyzer.value; });
    }

    function showDesc() {
        const a = current();
        $desc.textContent = a ? a.description : '';
        $examples.replaceChildren();
        if (!a) return;
        $examples.appendChild(A.el('span', 'muted', '예시:'));
        analyzers.forEach(function (info) {
            if ($examples.querySelector('[data-t="' + CSS.escape(info.example) + '"]')) return;
            const b = A.el('button', 'chip', info.example);
            b.type = 'button';
            b.dataset.t = info.example;
            b.addEventListener('click', function () { $text.value = info.example; run(); });
            $examples.appendChild(b);
        });
    }

    function renderResult(r) {
        $result.replaceChildren();
        const summary = A.el('div', 'card');
        summary.appendChild(A.el('h2', null, '분석 결과 (' + r.tokens.length + '개 단어)'));
        const words = r.tokens.map(function (t) { return t.token; }).join('  |  ');
        summary.appendChild(A.el('div', 'big', words || '(결과 없음)'));
        summary.appendChild(A.el('div', 'sub', '이 단어들이 검색용 역색인에 저장되거나 검색에 사용됩니다.'));
        $result.appendChild(summary);

        if (!r.tokens.length) return;
        const table = A.el('table');
        table.style.marginTop = '14px';
        const head = A.el('tr');
        ['순서', '단어', '원문 시작', '원문 끝', '타입'].forEach(function (h) { head.appendChild(A.el('th', null, h)); });
        table.appendChild(head);
        r.tokens.forEach(function (t) {
            const tr = A.el('tr');
            tr.appendChild(A.el('td', null, t.position));
            const td = A.el('td');
            td.appendChild(A.el('code', null, t.token));
            tr.appendChild(td);
            tr.appendChild(A.el('td', null, t.startOffset));
            tr.appendChild(A.el('td', null, t.endOffset));
            tr.appendChild(A.el('td', null, t.type));
            table.appendChild(tr);
        });
        $result.appendChild(table);
    }

    async function run() {
        const text = $text.value.trim();
        if (!text) {
            A.showError($result, '분석할 문장을 입력해 주세요.');
            return;
        }
        $run.disabled = true;
        try {
            const url = '/api/admin/analyze?analyzer=' + encodeURIComponent($analyzer.value)
                + '&text=' + encodeURIComponent(text);
            renderResult(await A.getJson(url));
        } catch (e) {
            A.showError($result, '분석 실패: ' + e.message);
        } finally {
            $run.disabled = false;
        }
    }

    $analyzer.addEventListener('change', showDesc);
    $run.addEventListener('click', run);
    $text.addEventListener('keydown', function (e) { if (e.key === 'Enter') run(); });

    (async function init() {
        try {
            analyzers = await A.getJson('/api/admin/analyzers');
            analyzers.forEach(function (a) {
                const opt = A.el('option', null, a.name);
                opt.value = a.name;
                $analyzer.appendChild(opt);
            });
            showDesc();
            $text.value = analyzers.length ? analyzers[0].example : '';
            if (analyzers.length) $run.click();
        } catch (e) {
            A.showError($result, '분석기 목록을 불러오지 못했습니다: ' + e.message);
        }
    })();
})();
