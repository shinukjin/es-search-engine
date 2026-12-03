(function () {
    const $form = document.getElementById('form');
    const $q = document.getElementById('q');
    const $suggest = document.getElementById('suggest');
    const $searchBtn = document.getElementById('searchBtn');
    const $clearBtn = document.getElementById('clearBtn');
    const $home = document.getElementById('home');
    const $popular = document.getElementById('popular');
    const $recent = document.getElementById('recent');
    const $clearRecent = document.getElementById('clearRecent');
    const $results = document.getElementById('results');
    const $summary = document.getElementById('summary');
    const $items = document.getElementById('items');
    const $state = document.getElementById('state');

    const RECENT_KEY = 'search.recent';
    let debounceTimer = null;
    let suggestSeq = 0;
    let searchSeq = 0;
    let activeIndex = -1;
    let suggestions = [];

    async function getJson(url) {
        const res = await fetch(url);
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.json();
    }

    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }

    function syncClear() {
        const has = $q.value.length > 0;
        $clearBtn.hidden = !has;
        $form.classList.toggle('has-text', has);
    }

    // ---------- 최근 검색어 (브라우저 저장) ----------
    function loadRecent() {
        try { return JSON.parse(localStorage.getItem(RECENT_KEY)) || []; } catch (e) { return []; }
    }

    function saveRecent(keyword) {
        const list = loadRecent().filter(function (k) { return k !== keyword; });
        list.unshift(keyword);
        try { localStorage.setItem(RECENT_KEY, JSON.stringify(list.slice(0, 8))); } catch (e) { /* 저장 불가 시 무시 */ }
    }

    function renderRecent() {
        const list = loadRecent();
        $recent.replaceChildren();
        $clearRecent.hidden = !list.length;
        if (!list.length) {
            $recent.appendChild(el('li', 'muted', '검색하면 여기에 기록됩니다.'));
            return;
        }
        list.forEach(function (k) {
            const li = el('li');
            const b = el('button', null, k);
            b.type = 'button';
            b.addEventListener('click', function () { run(k); });
            li.appendChild(b);
            $recent.appendChild(li);
        });
    }

    $clearRecent.addEventListener('click', function () {
        try { localStorage.removeItem(RECENT_KEY); } catch (e) { /* 무시 */ }
        renderRecent();
    });

    // ---------- 자동완성 ----------
    function hideSuggest() {
        $suggest.hidden = true;
        $suggest.replaceChildren();
        $q.setAttribute('aria-expanded', 'false');
        activeIndex = -1;
        suggestions = [];
    }

    // 입력한 글자와 일치하는 앞부분을 굵게 표시
    function appendMarked(li, name, keyword) {
        const i = name.toLowerCase().indexOf(keyword.toLowerCase());
        if (i < 0 || !keyword) { li.textContent = name; return; }
        li.appendChild(document.createTextNode(name.substring(0, i)));
        li.appendChild(el('b', null, name.substring(i, i + keyword.length)));
        li.appendChild(document.createTextNode(name.substring(i + keyword.length)));
    }

    function renderSuggest(names, keyword) {
        $suggest.replaceChildren();
        activeIndex = -1;
        suggestions = names;
        if (!names.length) { hideSuggest(); return; }
        names.forEach(function (name) {
            const li = el('li');
            li.setAttribute('role', 'option');
            appendMarked(li, name, keyword);
            li.addEventListener('mousedown', function (e) {
                e.preventDefault();
                run(name);
            });
            $suggest.appendChild(li);
        });
        $suggest.hidden = false;
        $q.setAttribute('aria-expanded', 'true');
    }

    async function loadSuggest() {
        const keyword = $q.value.trim();
        if (!keyword) { hideSuggest(); return; }
        const seq = ++suggestSeq;
        try {
            const names = await getJson('/api/search/autocomplete?size=8&q=' + encodeURIComponent(keyword));
            if (seq === suggestSeq) renderSuggest(names, keyword); // 오래된 응답은 무시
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
    }

    $q.addEventListener('input', function () {
        syncClear();
        clearTimeout(debounceTimer);
        debounceTimer = setTimeout(loadSuggest, 200);
    });

    $q.addEventListener('keydown', function (e) {
        const open = !$suggest.hidden;
        if (e.key === 'ArrowDown' && open) { e.preventDefault(); moveActive(1); }
        else if (e.key === 'ArrowUp' && open) { e.preventDefault(); moveActive(-1); }
        else if (e.key === 'Escape') { hideSuggest(); }
        else if (e.key === 'Enter' && open && activeIndex >= 0) {
            e.preventDefault();
            run(suggestions[activeIndex]);
        }
    });

    $q.addEventListener('blur', function () { setTimeout(hideSuggest, 120); });

    $clearBtn.addEventListener('click', function () {
        $q.value = '';
        syncClear();
        hideSuggest();
        showHome(true);
        $q.focus();
    });

    // '/' 키로 검색창 포커스
    document.addEventListener('keydown', function (e) {
        const tag = (document.activeElement && document.activeElement.tagName) || '';
        if (e.key === '/' && tag !== 'INPUT' && tag !== 'TEXTAREA') {
            e.preventDefault();
            $q.focus();
            $q.select();
        }
    });

    // ---------- 검색 ----------
    function showHome(updateUrl) {
        searchSeq++;
        $results.hidden = true;
        $home.hidden = false;
        document.title = '상품 검색';
        if (updateUrl) history.pushState(null, '', location.pathname);
    }

    function showState(kind, title, message, actions) {
        $items.replaceChildren();
        $summary.textContent = '';
        $state.className = 'state' + (kind === 'error' ? ' error' : '');
        $state.replaceChildren(el('h3', null, title), el('p', null, message));
        if (actions) $state.appendChild(actions);
        $state.hidden = false;
    }

    function renderSkeleton() {
        $state.hidden = true;
        $items.replaceChildren();
        for (let i = 0; i < 8; i++) {
            const li = el('li', 'item skeleton');
            li.setAttribute('aria-hidden', 'true');
            li.append(el('div', 'thumb'), el('div', 'body'));
            $items.appendChild(li);
        }
    }

    function renderResult(data) {
        $items.replaceChildren();
        $state.hidden = true;
        const total = data.total.toLocaleString('ko-KR');
        $summary.replaceChildren(
            document.createTextNode('“'), el('strong', null, data.query), document.createTextNode('” 검색 결과 '),
            el('strong', null, total + '건'),
            document.createTextNode(data.items.length < data.total ? ' · 상위 ' + data.items.length + '건 표시' : ''),
            document.createTextNode(' · ' + data.tookMs + 'ms'));
        data.items.forEach(function (p) {
            const li = el('li', 'item');
            const thumb = el('div', 'thumb', (p.brand || p.name || '?').charAt(0));
            thumb.style.setProperty('--h', hue(p.category || p.brand || p.name));
            thumb.setAttribute('aria-hidden', 'true');
            const body = el('div', 'body');
            if (p.brand) body.appendChild(el('div', 'brand-name', p.brand));
            body.appendChild(el('div', 'name', p.name));
            const price = el('div', 'price', Number(p.price).toLocaleString('ko-KR'));
            price.appendChild(el('small', null, '원'));
            body.appendChild(price);
            if (p.category) body.appendChild(el('span', 'cat', p.category));
            if (p.description) body.appendChild(el('div', 'desc', p.description));
            li.append(thumb, body);
            $items.appendChild(li);
        });
    }

    // 카테고리별로 고정된 색상(이미지 대신 쓰는 썸네일 배경)
    function hue(text) {
        let h = 0;
        for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 2654435761) >>> 0;
        return [12, 38, 150, 185, 212, 262, 320, 345][(h >>> 16) % 8];
    }

    // 격자/목록 보기 전환 (브라우저에 기억)
    const $viewGrid = document.getElementById('viewGrid');
    const $viewList = document.getElementById('viewList');
    function setView(mode) {
        $items.classList.toggle('list', mode === 'list');
        $viewGrid.setAttribute('aria-pressed', String(mode !== 'list'));
        $viewList.setAttribute('aria-pressed', String(mode === 'list'));
        try { localStorage.setItem('search.view', mode); } catch (e) { /* 무시 */ }
    }
    $viewGrid.addEventListener('click', function () { setView('grid'); });
    $viewList.addEventListener('click', function () { setView('list'); });
    try { setView(localStorage.getItem('search.view') === 'list' ? 'list' : 'grid'); } catch (e) { setView('grid'); }

    function popularChips() {
        const box = el('div', 'chips');
        $popular.querySelectorAll('button span').forEach(function (s) {
            const b = el('button', null, s.textContent);
            b.type = 'button';
            b.addEventListener('click', function () { run(s.textContent); });
            box.appendChild(b);
        });
        return box.childElementCount ? box : null;
    }

    async function search(keyword) {
        const seq = ++searchSeq;
        $home.hidden = true;
        $results.hidden = false;
        $summary.textContent = '검색 중…';
        renderSkeleton();
        $searchBtn.disabled = true;
        try {
            const data = await getJson('/api/search?size=20&q=' + encodeURIComponent(keyword));
            if (seq !== searchSeq) return;
            document.title = keyword + ' - 상품 검색';
            if (!data.items.length) {
                const chips = popularChips();
                showState('empty', '“' + keyword + '”에 맞는 상품이 없습니다',
                    '띄어쓰기나 철자를 바꾸거나 더 짧은 단어로 검색해 보세요.' + (chips ? ' 많이 찾는 검색어는 다음과 같습니다.' : ''), chips);
                $summary.textContent = '검색 결과 0건 · ' + data.tookMs + 'ms';
            } else {
                renderResult(data);
            }
            setTimeout(loadPopular, 400); // 로그는 비동기 저장이라 약간 대기
        } catch (e) {
            if (seq !== searchSeq) return;
            const retry = el('button', 'retry', '다시 검색');
            retry.type = 'button';
            retry.addEventListener('click', function () { search(keyword); });
            showState('error', '검색하지 못했습니다', '서버에 연결할 수 없거나 응답이 늦습니다. (' + e.message + ')', retry);
        } finally {
            if (seq === searchSeq) $searchBtn.disabled = false;
        }
    }

    // 검색 실행: 입력창 갱신 + URL 기록 + 최근 검색어 저장
    function run(keyword, skipHistory) {
        keyword = (keyword || '').trim();
        if (!keyword) return;
        clearTimeout(debounceTimer);
        suggestSeq++;
        hideSuggest();
        $q.value = keyword;
        syncClear();
        if (!skipHistory) history.pushState(null, '', '?q=' + encodeURIComponent(keyword));
        saveRecent(keyword);
        renderRecent();
        search(keyword);
    }

    $form.addEventListener('submit', function (e) {
        e.preventDefault();
        run($q.value);
    });

    window.addEventListener('popstate', function () {
        const k = new URLSearchParams(location.search).get('q');
        if (k) { $q.value = k; syncClear(); search(k); } else { $q.value = ''; syncClear(); showHome(false); }
    });

    // ---------- 인기 검색어 ----------
    async function loadPopular() {
        try {
            const list = await getJson('/api/search/popular?days=7&size=10');
            $popular.replaceChildren();
            if (!list.length) {
                $popular.appendChild(el('li', 'muted', '아직 검색 기록이 없습니다. 첫 검색을 해 보세요.'));
                return;
            }
            list.forEach(function (k) {
                const li = el('li');
                const b = el('button');
                b.type = 'button';
                b.append(el('span', null, k.keyword), el('small', null, k.count + '회'));
                b.addEventListener('click', function () { run(k.keyword); });
                li.appendChild(b);
                $popular.appendChild(li);
            });
        } catch (e) {
            $popular.replaceChildren(el('li', 'muted', '인기 검색어를 불러오지 못했습니다.'));
        }
    }

    // ---------- 시작 ----------
    renderRecent();
    loadPopular();
    const initial = new URLSearchParams(location.search).get('q');
    if (initial) run(initial, true);
    syncClear();
})();
