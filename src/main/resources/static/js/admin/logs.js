(function () {
    const A = window.Admin;
    const $thead = document.getElementById('thead');
    const $tbody = document.getElementById('tbody');
    const $days = document.getElementById('days');
    const $hint = document.getElementById('hint');
    const $msg = document.getElementById('msg');
    const $tableWrap = document.getElementById('tableWrap');
    const $analysisWrap = document.getElementById('analysisWrap');
    let tab = 'recent';
    let dailyChart;
    let topChart;

    const TABS = {
        recent: {
            hint: '가장 최근 검색 50건입니다. 기간 선택은 적용되지 않습니다. (MSSQL)',
            head: ['검색어', '결과 수', '검색 시각'],
            url: function () { return '/api/admin/logs/recent?size=50'; },
            row: function (r) { return [r.keyword, A.fmtNumber(r.resultCount), A.fmtDateTime(r.searchedAt)]; }
        },
        zero: {
            hint: '결과가 0건이었던 검색어입니다. 동의어/사전 보강 후보로 활용하세요. (MSSQL)',
            head: ['검색어', '검색 횟수'],
            url: function () { return '/api/admin/logs/zero-result?days=' + $days.value; },
            row: function (r) { return [r.keyword, A.fmtNumber(r.count)]; }
        },
        popular: {
            hint: '선택한 기간 동안 가장 많이 검색된 상위 20개입니다. (MSSQL)',
            head: ['순위', '검색어', '검색 횟수'],
            url: function () { return '/api/admin/logs/popular?days=' + $days.value; },
            row: function (r, i) { return [String(i + 1), r.keyword, A.fmtNumber(r.count)]; }
        }
    };

    function destroyCharts() {
        if (dailyChart) { dailyChart.destroy(); dailyChart = null; }
        if (topChart) { topChart.destroy(); topChart = null; }
    }

    async function loadAnalysis() {
        $hint.textContent = 'ES search_logs 집계입니다. 일별 검색량·인기 검색어·0건 비율을 보여줍니다.';
        $days.disabled = false;
        $tableWrap.hidden = true;
        $analysisWrap.hidden = false;
        destroyCharts();
        const r = await A.getJson('/api/admin/logs/analysis?days=' + $days.value);
        document.getElementById('aTotal').textContent = A.fmtNumber(r.total) + '건';
        document.getElementById('aZero').textContent =
            (r.zeroRate * 100).toFixed(1) + '% (' + A.fmtNumber(r.zeroCount) + '건)';
        dailyChart = new Chart(document.getElementById('dailyChart'), {
            type: 'line',
            data: {
                labels: r.daily.map(function (b) { return b.key; }),
                datasets: [{ label: '검색 수', data: r.daily.map(function (b) { return b.count; }),
                    borderColor: '#3b6fd4', tension: 0.2, fill: false }]
            },
            options: { plugins: { legend: { display: false } }, scales: { y: { beginAtZero: true, ticks: { precision: 0 } } } }
        });
        topChart = new Chart(document.getElementById('topChart'), {
            type: 'bar',
            data: {
                labels: r.topKeywords.map(function (b) { return b.key; }),
                datasets: [{ label: '횟수', data: r.topKeywords.map(function (b) { return b.count; }),
                    backgroundColor: '#2f9e6e' }]
            },
            options: {
                indexAxis: 'y',
                plugins: { legend: { display: false } },
                scales: { x: { beginAtZero: true, ticks: { precision: 0 } } }
            }
        });
    }

    async function loadTable() {
        const t = TABS[tab];
        $hint.textContent = t.hint;
        $days.disabled = tab === 'recent';
        $tableWrap.hidden = false;
        $analysisWrap.hidden = true;
        destroyCharts();
        const rows = await A.getJson(t.url());
        $thead.replaceChildren();
        const hr = A.el('tr');
        const isNum = function (h) { return h === '결과 수' || h === '검색 횟수' || h === '순위'; };
        t.head.forEach(function (h) { hr.appendChild(A.el('th', isNum(h) ? 'num' : null, h)); });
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
            t.row(r, i).forEach(function (c, ci) { tr.appendChild(A.el('td', isNum(t.head[ci]) ? 'num' : null, c)); });
            $tbody.appendChild(tr);
        });
    }

    async function load() {
        $msg.replaceChildren();
        try {
            if (tab === 'analysis') await loadAnalysis();
            else await loadTable();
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
