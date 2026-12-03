(function () {
    const A = window.Admin;

    function bar(id, labels, data, color, horizontal) {
        new Chart(document.getElementById(id), {
            type: 'bar',
            data: { labels: labels, datasets: [{ label: '상품 수', data: data, backgroundColor: color }] },
            options: {
                indexAxis: horizontal ? 'y' : 'x',
                plugins: { legend: { display: false } },
                scales: { [horizontal ? 'x' : 'y']: { beginAtZero: true, ticks: { precision: 0, autoSkip: false, font: { size: 12 } }, grid: { color: '#eef0f3' } }, [horizontal ? 'y' : 'x']: { ticks: { autoSkip: false }, grid: { display: false } } }
            }
        });
    }

    async function load() {
        try {
            const r = await A.getJson('/api/admin/stats');
            document.getElementById('total').textContent = '전체 ' + A.fmtNumber(r.total) + '건';
            bar('catChart', r.categories.map(function (b) { return b.key; }),
                r.categories.map(function (b) { return b.count; }), '#ff5a1f', true);
            bar('brandChart', r.brands.map(function (b) { return b.key; }),
                r.brands.map(function (b) { return b.count; }), '#1b1d22', true);
            bar('priceChart', r.prices.map(function (b) {
                const s = Number(b.key);
                return A.fmtNumber(s / 10000) + '만~' + A.fmtNumber((s + 50000) / 10000) + '만';
            }), r.prices.map(function (b) { return b.count; }), '#ff9a6e', false);
        } catch (e) {
            A.showError(document.getElementById('msg'), '통계 조회 실패: ' + e.message);
        }
    }
    load();
})();
