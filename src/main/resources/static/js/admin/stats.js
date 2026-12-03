(function () {
    const A = window.Admin;

    function bar(id, labels, data, color, horizontal) {
        new Chart(document.getElementById(id), {
            type: 'bar',
            data: { labels: labels, datasets: [{ label: '상품 수', data: data, backgroundColor: color }] },
            options: {
                indexAxis: horizontal ? 'y' : 'x',
                plugins: { legend: { display: false } },
                scales: { [horizontal ? 'x' : 'y']: { beginAtZero: true, ticks: { precision: 0 } } }
            }
        });
    }

    async function load() {
        try {
            const r = await A.getJson('/api/admin/stats');
            document.getElementById('total').textContent = '전체 ' + A.fmtNumber(r.total) + '건';
            bar('catChart', r.categories.map(function (b) { return b.key; }),
                r.categories.map(function (b) { return b.count; }), '#3b6fd4', true);
            bar('brandChart', r.brands.map(function (b) { return b.key; }),
                r.brands.map(function (b) { return b.count; }), '#2f9e6e', true);
            bar('priceChart', r.prices.map(function (b) {
                const s = Number(b.key);
                return A.fmtNumber(s / 10000) + '만~' + A.fmtNumber((s + 50000) / 10000) + '만';
            }), r.prices.map(function (b) { return b.count; }), '#d98a2b', false);
        } catch (e) {
            A.showError(document.getElementById('msg'), '통계 조회 실패: ' + e.message);
        }
    }
    load();
})();
