(function () {
    const $q = document.getElementById('q');
    const $suggest = document.getElementById('suggest');
    const $searchBtn = document.getElementById('searchBtn');
    const $popular = document.getElementById('popular');
    const $reindexBtn = document.getElementById('reindexBtn');
    const $reindexMsg = document.getElementById('reindexMsg');
    const $summary = document.getElementById('summary');
    const $items = document.getElementById('items');

    let debounceTimer = null;
    let suggestSeq = 0;
    let activeIndex = -1;

    async function getJson(url, options) {
        const res = await fetch(url, options);
        if (!res.ok) {
            throw new Error('HTTP ' + res.status);
        }
        return res.json();
    }

    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }

    // ---------- 자동완성 ----------
    function hideSuggest() {
        $suggest.hidden = true;
        $suggest.replaceChildren();
        activeIndex = -1;
    }

    function renderSuggest(names) {
        $suggest.replaceChildren();
        activeIndex = -1;
        if (!names.length) {
            $suggest.hidden = true;
            return;
        }
        names.forEach(function (name) {
            const li = el('li', null, name);
            li.addEventListener('mousedown', function (e) {
                e.preventDefault();
                $q.value = name;
                hideSuggest();
                search();
            });
            $suggest.appendChild(li);
        });
        $suggest.hidden = false;
    }

    async function loadSuggest() {
        const keyword = $q.value.trim();
        if (!keyword) {
            hideSuggest();
            return;
        }
        const seq = ++suggestSeq;
        try {
            const names = await getJson('/api/search/autocomplete?size=8&q=' + encodeURIComponent(keyword));
            if (seq === suggestSeq) renderSuggest(names); // 오래된 응답은 무시
        } catch (e) {
            hideSuggest();
        }
    }

    function moveActive(delta) {
        const lis = $suggest.querySelectorAll('li');
        if (!lis.length) return;
        if (activeIndex >= 0) lis[activeIndex].classList.remove('active');
        activeIndex = (activeIndex + delta + lis.length) % lis.length;
        lis[activeIndex].classList.add('active');
        $q.value = lis[activeIndex].textContent;
    }

    $q.addEventListener('input', function () {
        clearTimeout(debounceTimer);
        debounceTimer = setTimeout(loadSuggest, 250);
    });

    $q.addEventListener('keydown', function (e) {
        if (e.key === 'ArrowDown' && !$suggest.hidden) { e.preventDefault(); moveActive(1); }
        else if (e.key === 'ArrowUp' && !$suggest.hidden) { e.preventDefault(); moveActive(-1); }
        else if (e.key === 'Escape') { hideSuggest(); }
        else if (e.key === 'Enter') {
            clearTimeout(debounceTimer);
            suggestSeq++;
            hideSuggest();
            search();
        }
    });

    $q.addEventListener('blur', function () { setTimeout(hideSuggest, 100); });

    // ---------- 검색 ----------
    function renderResult(data) {
        $items.replaceChildren();
        $summary.className = 'summary';
        $summary.textContent = '"' + data.query + '" 검색 결과 ' + data.total.toLocaleString('ko-KR')
            + '건 (상위 ' + data.items.length + '건 표시, ' + data.tookMs + 'ms)';
        data.items.forEach(function (p) {
            const li = el('li', 'item');
            li.appendChild(el('div', 'name', p.name));
            const meta = el('div', 'meta');
            meta.appendChild(el('span', 'tag', p.brand || '-'));
            meta.appendChild(el('span', 'tag', p.category || '-'));
            meta.appendChild(el('span', 'price', Number(p.price).toLocaleString('ko-KR') + '원'));
            li.appendChild(meta);
            if (p.description) li.appendChild(el('div', 'desc', p.description));
            $items.appendChild(li);
        });
    }

    async function search() {
        const keyword = $q.value.trim();
        if (!keyword) return;
        $searchBtn.disabled = true;
        try {
            const data = await getJson('/api/search?size=20&q=' + encodeURIComponent(keyword));
            renderResult(data);
            setTimeout(loadPopular, 300); // 로그는 비동기 저장되므로 약간 대기
        } catch (e) {
            $items.replaceChildren();
            $summary.className = 'summary error';
            $summary.textContent = '검색 실패: ' + e.message;
        } finally {
            $searchBtn.disabled = false;
        }
    }

    $searchBtn.addEventListener('click', function () {
        hideSuggest();
        search();
    });

    // ---------- 인기 검색어 ----------
    async function loadPopular() {
        try {
            const list = await getJson('/api/search/popular?days=7&size=10');
            $popular.replaceChildren();
            if (!list.length) {
                $popular.appendChild(el('span', 'muted', '아직 검색 기록이 없습니다.'));
                return;
            }
            list.forEach(function (k) {
                const chip = el('button', 'chip', k.keyword);
                chip.type = 'button';
                chip.appendChild(el('small', null, String(k.count)));
                chip.addEventListener('click', function () {
                    $q.value = k.keyword;
                    search();
                });
                $popular.appendChild(chip);
            });
        } catch (e) {
            $popular.replaceChildren(el('span', 'muted error', '인기 검색어를 불러오지 못했습니다.'));
        }
    }

    // ---------- 전체 색인 ----------
    $reindexBtn.addEventListener('click', async function () {
        $reindexBtn.disabled = true;
        $reindexMsg.className = 'muted';
        $reindexMsg.textContent = '색인 중...';
        try {
            const r = await getJson('/api/admin/index/products', { method: 'POST' });
            $reindexMsg.textContent = '완료: ' + r.indexed.toLocaleString('ko-KR') + '건 (' + r.tookMs + 'ms)';
        } catch (e) {
            $reindexMsg.className = 'muted error';
            $reindexMsg.textContent = '색인 실패: ' + e.message;
        } finally {
            $reindexBtn.disabled = false;
        }
    });

    loadPopular();
})();
