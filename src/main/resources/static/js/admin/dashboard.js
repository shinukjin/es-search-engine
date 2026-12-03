(function () {
    const A = window.Admin;
    const $cards = document.getElementById('cards');
    const $banner = document.getElementById('syncBanner');
    const $msg = document.getElementById('actionMsg');
    const $refresh = document.getElementById('refreshBtn');
    const $reindex = document.getElementById('reindexBtn');

    function statusClass(code) {
        if (code === 'green') return 'ok';
        if (code === 'yellow') return 'warn';
        if (code === 'red') return 'bad';
        return 'bad';
    }

    function syncClass(code) {
        if (code === 'IN_SYNC') return 'ok';
        if (code === 'OUT_OF_SYNC') return 'warn';
        if (code === 'NOT_INDEXED') return 'info';
        return 'bad';
    }

    function syncLabel(code) {
        return { IN_SYNC: '일치', OUT_OF_SYNC: '재색인 필요', NOT_INDEXED: '색인 전', UNKNOWN: '확인 불가' }[code] || code;
    }

    function card(title, valueNode, sub) {
        const c = A.el('div', 'card');
        c.appendChild(A.el('h2', null, title));
        c.appendChild(valueNode);
        if (sub) c.appendChild(A.el('div', 'sub', sub));
        return c;
    }

    function big(text) {
        return A.el('div', 'big', text);
    }

    function badge(text, cls) {
        const b = A.el('span', 'badge ' + cls, text);
        return b;
    }

    function render(d) {
        $banner.hidden = false;
        $banner.replaceChildren(
            badge(syncLabel(d.syncStatus), syncClass(d.syncStatus)),
            A.el('span', null, ' ' + d.syncMessage)
        );

        $cards.replaceChildren(
            card('클러스터 상태', badge(d.clusterStatusLabel || '-', statusClass(d.clusterStatus)),
                d.esVersion ? 'Elasticsearch ' + d.esVersion : null),
            card('products 인덱스', big(d.indexExists ? '있음' : '없음'),
                d.primaryShards != null ? '주 샤드 ' + d.primaryShards + '개' : null),
            card('ES 문서 수', big(d.esDocCount != null ? A.fmtNumber(d.esDocCount) + '건' : '-'), '검색 대상 건수'),
            card('MSSQL 상품 수', big(A.fmtNumber(d.dbCount) + '건'), '원본 데이터 건수'),
            card('인덱스 용량', big(A.fmtBytes(d.storeBytes)), '주 샤드 기준'),
            card('한국어 분석기(Nori)', badge(d.noriInstalled ? '설치됨' : '미설치', d.noriInstalled ? 'ok' : 'bad'),
                'analysis-nori 플러그인')
        );
    }

    async function load() {
        $refresh.disabled = true;
        try {
            render(await A.getJson('/api/admin/dashboard'));
        } catch (e) {
            $banner.hidden = true;
            A.showError($cards, '현황을 불러오지 못했습니다: ' + e.message);
        } finally {
            $refresh.disabled = false;
        }
    }

    $refresh.addEventListener('click', load);

    $reindex.addEventListener('click', async function () {
        if (!window.confirm('products 인덱스를 삭제 후 MSSQL 전체 데이터로 다시 만듭니다. 계속할까요?')) return;
        $reindex.disabled = true;
        $msg.className = 'muted';
        $msg.textContent = '색인 중...';
        try {
            const r = await A.getJson('/api/admin/index/products', { method: 'POST' });
            $msg.textContent = '완료: ' + A.fmtNumber(r.indexed) + '건 (' + r.tookMs + 'ms)';
            await load();
        } catch (e) {
            $msg.className = 'muted error';
            $msg.textContent = '색인 실패: ' + e.message;
        } finally {
            $reindex.disabled = false;
        }
    });

    load();
})();
