(function () {
    const A = window.Admin;
    const $q = document.getElementById('q');
    const $size = document.getElementById('size');
    const $run = document.getElementById('runBtn');
    const $fields = document.getElementById('fieldsInfo');
    const $result = document.getElementById('result');

    // 원본 explain 설명의 앞부분을 한글로 풀어 보여준다. 매칭되지 않으면 원문만 표시한다.
    const LABELS = [
        [/^max of/, '필드별 점수 중 가장 큰 값'],
        [/^sum of/, '합계'],
        [/^weight\(/, '단어 가중 점수'],
        [/^score\(/, '단어 점수(BM25)'],
        [/^idf/, '희귀도(idf): 드문 단어일수록 높음'],
        [/^tf/, '빈도(tf): 문서에 자주 나올수록 높음'],
        [/^boost/, '가중치(boost)'],
        [/^n, number of documents containing term/, '이 단어가 들어 있는 문서 수'],
        [/^N, total number of documents/, '해당 필드를 가진 전체 문서 수'],
        [/^freq, occurrences of term/, '문서 안에서 단어가 나온 횟수'],
        [/^k1, term saturation/, '빈도 포화 계수(k1)'],
        [/^b, length normalization/, '길이 보정 계수(b)'],
        [/^dl, length of field/, '이 문서 필드의 길이'],
        [/^avgdl, average length of field/, '필드 평균 길이']
    ];

    function label(desc) {
        for (let i = 0; i < LABELS.length; i++) {
            if (LABELS[i][0].test(desc)) return LABELS[i][1];
        }
        return null;
    }

    function buildTree(node) {
        const li = A.el('li');
        const ko = label(node.description);
        li.appendChild(A.el('span', null, (ko ? ko + ' ' : '') + '= ' + Number(node.value).toFixed(3) + ' '));
        li.appendChild(A.el('span', 'muted', '[' + node.description + ']'));
        if (node.details && node.details.length) {
            const ul = A.el('ul');
            node.details.forEach(function (d) { ul.appendChild(buildTree(d)); });
            li.appendChild(ul);
        }
        return li;
    }

    function fieldBars(hit) {
        const wrap = A.el('div');
        wrap.style.margin = '10px 0';
        if (!hit.fieldScores.length) return wrap;
        const max = Math.max.apply(null, hit.fieldScores.map(function (f) { return f.score; })) || 1;
        hit.fieldScores.forEach(function (f) {
            const row = A.el('div');
            row.style.cssText = 'display:flex;align-items:center;gap:10px;margin:4px 0;font-size:13px';
            const name = A.el('div', null, f.field + ' (x' + f.boost + ')');
            name.style.width = '150px';
            const barWrap = A.el('div');
            barWrap.style.cssText = 'flex:1;background:#e3e9e6;border-radius:4px;height:14px;overflow:hidden';
            const bar = A.el('div');
            bar.style.cssText = 'height:100%;background:' + (f.winner ? '#ff5a1f' : '#ffc3a8') + ';width:' + (f.score / max * 100) + '%';
            barWrap.appendChild(bar);
            const val = A.el('div', null, f.score.toFixed(2) + (f.winner ? '  (최종)' : ''));
            val.style.width = '110px';
            row.append(name, barWrap, val);
            wrap.appendChild(row);
        });
        return wrap;
    }

    function renderHit(hit, rank) {
        const card = A.el('div', 'card');
        card.style.marginBottom = '12px';
        const head = A.el('div');
        head.style.cssText = 'display:flex;justify-content:space-between;align-items:baseline;gap:12px';
        head.appendChild(A.el('strong', null, rank + '위  ' + (hit.name || '(이름 없음)')));
        head.appendChild(A.el('span', 'big', hit.score.toFixed(3) + '점'));
        card.appendChild(head);
        card.appendChild(A.el('div', 'sub', [hit.brand, hit.category, hit.price != null ? A.fmtNumber(hit.price) + '원' : null,
            'ID ' + hit.id].filter(Boolean).join(' · ')));
        card.appendChild(fieldBars(hit));
        card.appendChild(A.el('div', null, hit.summary));

        if (hit.explanation) {
            const details = A.el('details');
            details.style.marginTop = '8px';
            details.appendChild(A.el('summary', 'muted', '원본 계산 내역 보기 (Lucene explain, 영문 표기)'));
            const ul = A.el('ul');
            ul.style.cssText = 'font-size:12px;line-height:1.6';
            ul.appendChild(buildTree(hit.explanation));
            details.appendChild(ul);
            card.appendChild(details);
        }
        return card;
    }

    function render(r) {
        $fields.textContent = '검색 대상 필드(가중치): ' + r.fields.join(', ');
        $result.replaceChildren();
        const head = A.el('div', 'card');
        head.style.marginBottom = '12px';
        head.appendChild(A.el('h2', null, '"' + r.query + '" 일치 ' + A.fmtNumber(r.total) + '건 중 상위 ' + r.hits.length + '건'));
        head.appendChild(A.el('div', 'sub',
            '점수는 BM25로 계산됩니다. 여러 필드에 걸쳐 일치하면 그중 가장 높은 필드 점수가 총점이 됩니다(best_fields).'));
        $result.appendChild(head);
        if (!r.hits.length) {
            $result.appendChild(A.el('p', 'muted', '일치하는 결과가 없습니다.'));
            return;
        }
        r.hits.forEach(function (h, i) { $result.appendChild(renderHit(h, i + 1)); });
    }

    async function run() {
        const q = $q.value.trim();
        if (!q) {
            A.showError($result, '검색어를 입력해 주세요.');
            return;
        }
        $run.disabled = true;
        try {
            render(await A.getJson('/api/admin/debug?size=' + encodeURIComponent($size.value) + '&q=' + encodeURIComponent(q)));
        } catch (e) {
            A.showError($result, '분석 실패: ' + e.message);
        } finally {
            $run.disabled = false;
        }
    }

    $run.addEventListener('click', run);
    $q.addEventListener('keydown', function (e) { if (e.key === 'Enter') run(); });
    $q.value = '무선 이어폰';
    run();
})();
