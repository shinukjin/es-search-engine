(function () {
    const A = window.Admin;
    const $thead = document.getElementById('thead');
    const $tbody = document.getElementById('tbody');
    const $days = document.getElementById('days');
    const $hint = document.getElementById('hint');
    const $msg = document.getElementById('msg');
    let tab = 'recent';

    const TABS = {
        recent: {
            hint: '가장 최근 검색 50건입니다. 기간 선택은 적용되지 않습니다.',
            head: ['검색어', '결과 수', '검색 시각'],
            url: function () { return '/api/admin/logs/recent?size=50'; },
            row: function (r) { return [r.keyword, A.fmtNumber(r.resultCount), A.fmtDateTime(r.searchedAt)]; }
        },
        zero: {
            hint: '결과가 0건이었던 검색어입니다. 동의어/사전 보강 후보로 활용하세요.',
            head: ['검색어', '검색 횟수'],
            url: function () { return '/api/admin/logs/zero-result?days=' + $days.value; },
            row: function (r) { return [r.keyword, A.fmtNumber(r.count)]; }
        },
        popular: {
            hint: '선택한 기간 동안 가장 많이 검색된 상위 20개입니다.',
            head: ['순위', '검색어', '검색 횟수'],
            url: function () { return '/api/admin/logs/popular?days=' + $days.value; },
            row: function (r, i) { return [String(i + 1), r.keyword, A.fmtNumber(r.count)]; }
        }
    };

    async function load() {
        const t = TABS[tab];
        $hint.textContent = t.hint;
        $days.disabled = tab === 'recent';
        $msg.replaceChildren();
        try {
            const rows = await A.getJson(t.url());
            $thead.replaceChildren();
            const hr = A.el('tr');
            t.head.forEach(function (h) { hr.appendChild(A.el('th', null, h)); });
            $thead.appendChild(hr);
            $tbody.replaceChildren();
            if (!rows.length) {
                const tr = A.el('tr');
                const td = A.el('td', 'muted', '데이터가 없습니다.');
                td.colSpan = t.head.length;
                tr.appendChild(td);
                $tbody.appendChild(tr);
                return;
            }
            rows.forEach(function (r, i) {
                const tr = A.el('tr');
                t.row(r, i).forEach(function (c) { tr.appendChild(A.el('td', null, c)); });
                $tbody.appendChild(tr);
            });
        } catch (e) {
            A.showError($msg, '조회 실패: ' + e.message);
        }
    }

    document.querySelectorAll('.tab').forEach(function (b) {
        b.addEventListener('click', function () {
            tab = b.dataset.tab;
            document.querySelectorAll('.tab').forEach(function (x) { x.classList.toggle('primary', x === b); });
            load();
        });
    });
    $days.addEventListener('change', load);
    document.getElementById('refresh').addEventListener('click', load);
    load();
})();
