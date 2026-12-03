(function () {
    const A = window.Admin;

    function bar(id, labels, data, color, horizontal) {
        new Chart(document.getElementById(id), {
            type: 'bar',
            data: { labels: labels, datasets: [{ label: '문서 수', data: data, backgroundColor: color }] },
            options: {
                indexAxis: horizontal ? 'y' : 'x',
                plugins: { legend: { display: false } },
                scales: { [horizontal ? 'x' : 'y']: { beginAtZero: true, ticks: { precision: 0, autoSkip: false, font: { size: 12 } }, grid: { color: '#eef0f3' } }, [horizontal ? 'y' : 'x']: { ticks: { autoSkip: false }, grid: { display: false } } }
            }
        });
    }

    // 큰 수를 읽기 쉽게 (예: 50000 -> 5만)
    function compact(n) {
        if (n >= 100000000) return A.fmtNumber(n / 100000000) + '억';
        if (n >= 10000) return A.fmtNumber(n / 10000) + '만';
        return A.fmtNumber(n);
    }

    function section(cardId, titleId, title, hasData) {
        document.getElementById(cardId).hidden = !hasData;
        if (hasData) document.getElementById(titleId).textContent = title;
    }

    async function load() {
        try {
            const r = await A.getJson('/api/admin/stats');
            document.getElementById('total').textContent = '전체 ' + A.fmtNumber(r.total) + '건';
            const hasCat = !!r.tagField && r.categories.length > 0;
            const hasBrand = !!r.subtitleField && r.brands.length > 0;
            const hasPrice = !!r.priceField && r.prices.length > 0;
            section('catCard', 'catTitle', r.tagField + ' 별 문서 수', hasCat);
            section('brandCard', 'brandTitle', r.subtitleField + ' 별 문서 수 (상위 10)', hasBrand);
            section('priceCard', 'priceTitle', r.priceField + ' 분포 (' + compact(r.priceInterval) + ' 단위)', hasPrice);
            if (!hasCat && !hasBrand && !hasPrice) {
                A.showError(document.getElementById('msg'), '통계를 낼 필드가 없습니다. 인덱스 정의에서 필드의 역할(tag, subtitle, price)을 지정하세요.');
                return;
            }
            if (hasCat) bar('catChart', r.categories.map(function (b) { return b.key; }),
                r.categories.map(function (b) { return b.count; }), '#ff5a1f', true);
            if (hasBrand) bar('brandChart', r.brands.map(function (b) { return b.key; }),
                r.brands.map(function (b) { return b.count; }), '#1b1d22', true);
            if (hasPrice) bar('priceChart', r.prices.map(function (b) {
                const s = Number(b.key);
                return compact(s) + '~' + compact(s + r.priceInterval);
            }), r.prices.map(function (b) { return b.count; }), '#ff9a6e', false);
        } catch (e) {
            A.showError(document.getElementById('msg'), '통계 조회 실패: ' + e.message);
        }
    }
    load();
})();
