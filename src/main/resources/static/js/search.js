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
    let filters = {}; // { 필드명: [값, ...] }
    const $indexSel = document.getElementById('indexSel');
    let indexName = new URLSearchParams(location.search).get('index') || '';

    function recentKey() {
        return RECENT_KEY + (indexName ? ':' + indexName : '');
    }

    function api(path) {
        return indexName ? '/api/indexes/' + encodeURIComponent(indexName) + path : '/api' + path;
    }
    let debounceTimer = null;
    let suggestSeq = 0;
    let searchSeq = 0;
    let activeIndex = -1;
    let suggestions = [];

    function apiKey() {
        try { return localStorage.getItem('search.apiKey') || ''; } catch (e) { return ''; }
    }

    async function getJson(url) {
        const key = apiKey();
        const res = await fetch(url, key ? { headers: { 'X-API-Key': key } } : undefined);
        if (res.status === 401 || res.status === 403) {
            const err = new Error('HTTP ' + res.status);
            err.auth = true;
            throw err;
        }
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
        try { return JSON.parse(localStorage.getItem(recentKey())) || []; } catch (e) { return []; }
    }

    function saveRecent(keyword) {
        const list = loadRecent().filter(function (k) { return k !== keyword; });
        list.unshift(keyword);
        try { localStorage.setItem(recentKey(), JSON.stringify(list.slice(0, 8))); } catch (e) { /* 저장 불가 시 무시 */ }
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
        try { localStorage.removeItem(recentKey()); } catch (e) { /* 무시 */ }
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
            const names = await getJson(api('/search/autocomplete') + '?size=8&q=' + encodeURIComponent(keyword));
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
        document.title = '검색';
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

    // 서버가 <mark>만 남기고 나머지는 이스케이프해서 보낸다. mark 구간만 나눠 텍스트 노드로 넣는다.
    const decoder = document.createElement('textarea');
    function decode(t) { decoder.innerHTML = t; return decoder.value; }
    function setMarked(node, fragment, fallback) {
        node.replaceChildren();
        if (!fragment) { node.textContent = fallback; return; }
        fragment.split(/(<mark>.*?<\/mark>)/).forEach(function (part) {
            if (!part) return;
            const m = /^<mark>(.*)<\/mark>$/.exec(part);
            if (m) node.appendChild(el('mark', null, decode(m[1])));
            else node.appendChild(document.createTextNode(decode(part)));
        });
    }

    function renderResult(data) {
        $items.replaceChildren();
        $state.hidden = true;
        const total = data.total.toLocaleString('ko-KR');
        $summary.replaceChildren(
            document.createTextNode('“'), el('strong', null, data.query), document.createTextNode('” 검색 결과 '),
            el('strong', null, total + '건'),
            document.createTextNode(data.total > data.size ? ' · ' + data.page + '페이지' : ''),
            document.createTextNode(' · ' + data.tookMs + 'ms'));
        renderPager(data);
        renderFacets(data);
        const R = data.roles || {};
        data.items.forEach(function (p) {
            const title = p[R.title] != null ? String(p[R.title]) : String(p.id);
            const subtitle = R.subtitle ? p[R.subtitle] : null;
            const tag = R.tag ? p[R.tag] : null;
            const body = R.body ? p[R.body] : null;
            const priceV = R.price ? p[R.price] : null;
            const dateV = R.date ? p[R.date] : null;
            const hl = p._highlight || {};
            const li = el('li', 'item');
            const thumb = el('div', 'thumb', (subtitle || title || '?').toString().charAt(0));
            thumb.style.setProperty('--h', hue(String(tag || subtitle || title)));
            thumb.setAttribute('aria-hidden', 'true');
            const bodyEl = el('div', 'body');
            if (subtitle) { const sub = el('div', 'brand-name'); setMarked(sub, R.subtitle && hl[R.subtitle] && hl[R.subtitle][0], String(subtitle)); bodyEl.appendChild(sub); }
            { const nm = el('div', 'name'); setMarked(nm, R.title && hl[R.title] && hl[R.title][0], title); bodyEl.appendChild(nm); }
            if (priceV != null && priceV !== '') {
                const price = el('div', 'price', Number(priceV).toLocaleString('ko-KR'));
                price.appendChild(el('small', null, '원'));
                bodyEl.appendChild(price);
            } else if (dateV) {
                bodyEl.appendChild(el('div', 'brand-name', String(dateV).substring(0, 10)));
            }
            if (tag) bodyEl.appendChild(el('span', 'cat', String(tag)));
            if (body) { const d = el('div', 'desc'); setMarked(d, R.body && hl[R.body] && hl[R.body][0], String(body)); bodyEl.appendChild(d); }
            li.append(thumb, bodyEl);
            $items.appendChild(li);
        });
    }

    // ---------- 필터(패싯) ----------
    const $facets = document.getElementById('facets');

    function filterQuery() {
        let out = '';
        Object.keys(filters).forEach(function (f) {
            filters[f].forEach(function (v) { out += '&f.' + encodeURIComponent(f) + '=' + encodeURIComponent(v); });
        });
        return out;
    }

    function filtersFromUrl() {
        filters = {};
        new URLSearchParams(location.search).forEach(function (v, k) {
            if (k.indexOf('f.') === 0 && k.length > 2) (filters[k.substring(2)] = filters[k.substring(2)] || []).push(v);
        });
    }

    function toggleFilter(field, value) {
        const list = filters[field] || [];
        const i = list.indexOf(value);
        if (i >= 0) list.splice(i, 1); else list.push(value);
        if (list.length) filters[field] = list; else delete filters[field];
        goPage(1);
    }

    function renderFacets(data) {
        $facets.replaceChildren();
        // 선택된 값이 집계에서 빠져도(건수 0) 해제할 수 있도록 선택값은 항상 표시
        const rows = (data.facets || []).map(function (f) {
            const sel = filters[f.field] || [];
            const buckets = f.buckets.slice();
            sel.forEach(function (v) { if (!buckets.some(function (b) { return b.value === v; })) buckets.push({ value: v, count: 0 }); });
            return { field: f.field, buckets: buckets, sel: sel };
        });
        const any = rows.some(function (r) { return r.buckets.length > 1 || r.sel.length; });
        $facets.hidden = !any;
        if (!any) return;
        rows.forEach(function (r) {
            const box = el('div', 'facet');
            box.appendChild(el('h3', null, r.field));
            const ul = el('ul');
            r.buckets.forEach(function (b) {
                const li = el('li');
                const btn = el('button', null, b.value);
                btn.type = 'button';
                btn.setAttribute('aria-pressed', String(r.sel.indexOf(b.value) >= 0));
                btn.appendChild(el('small', null, b.count.toLocaleString('ko-KR')));
                btn.addEventListener('click', function () { toggleFilter(r.field, b.value); });
                li.appendChild(btn);
                ul.appendChild(li);
            });
            box.appendChild(ul);
            $facets.appendChild(box);
        });
        if (Object.keys(filters).length) {
            const reset = el('button', 'text reset', '필터 모두 해제');
            reset.type = 'button';
            reset.addEventListener('click', function () { filters = {}; goPage(1); });
            $facets.appendChild(reset);
        }
    }

    // ---------- 페이지 이동 ----------
    const $pager = document.getElementById('pager');
    const MAX_WINDOW = 10000; // 서버의 조회 상한(from+size)

    function renderPager(data) {
        $pager.replaceChildren();
        const last = Math.min(Math.ceil(data.total / data.size), Math.floor(MAX_WINDOW / data.size));
        $pager.hidden = last <= 1;
        if (last <= 1) return;
        const cur = data.page;
        function btn(label, page, opts) {
            const b = el('button', null, label);
            b.type = 'button';
            if (opts && opts.aria) b.setAttribute('aria-label', opts.aria);
            if (page === cur && !(opts && opts.nav)) b.setAttribute('aria-current', 'page');
            if (opts && opts.disabled) b.disabled = true;
            else b.addEventListener('click', function () { goPage(page); });
            return b;
        }
        $pager.appendChild(btn('‹', cur - 1, { nav: true, disabled: cur <= 1, aria: '이전 페이지' }));
        const pages = new Set([1, last, cur - 2, cur - 1, cur, cur + 1, cur + 2]);
        let prev = 0;
        Array.from(pages).filter(function (p) { return p >= 1 && p <= last; })
            .sort(function (a, b) { return a - b; }).forEach(function (p) {
                if (p - prev > 1) $pager.appendChild(el('span', 'gap', '…'));
                $pager.appendChild(btn(String(p), p));
                prev = p;
            });
        $pager.appendChild(btn('›', cur + 1, { nav: true, disabled: cur >= last, aria: '다음 페이지' }));
    }

    function goPage(p) {
        const keyword = $q.value.trim();
        if (!keyword) return;
        history.pushState(null, '', urlFor(keyword, p));
        search(keyword, p);
        window.scrollTo({ top: 0, behavior: 'smooth' });
    }

    function urlFor(keyword, p) {
        return '?' + (indexName ? 'index=' + encodeURIComponent(indexName) + '&' : '')
            + 'q=' + encodeURIComponent(keyword) + filterQuery() + (p > 1 ? '&page=' + p : '');
    }

    function pageParam() {
        const p = parseInt(new URLSearchParams(location.search).get('page'), 10);
        return p > 0 ? p : 1;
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

    async function search(keyword, page) {
        page = page || 1;
        const seq = ++searchSeq;
        $home.hidden = true;
        $results.hidden = false;
        $pager.hidden = true;
        $summary.textContent = '검색 중…';
        renderSkeleton();
        $searchBtn.disabled = true;
        try {
            const data = await getJson(api('/search') + '?size=20&page=' + page + '&q=' + encodeURIComponent(keyword) + filterQuery());
            if (seq !== searchSeq) return;
            document.title = keyword + ' - 검색';
            if (!data.items.length) {
                $facets.hidden = true;
                let chips = popularChips();
                if (Object.keys(filters).length) {
                    chips = el('button', 'retry', '필터 모두 해제');
                    chips.type = 'button';
                    chips.addEventListener('click', function () { filters = {}; goPage(1); });
                }
                showState('empty', '“' + keyword + '”에 맞는 결과가 없습니다',
                    '띄어쓰기나 철자를 바꾸거나 더 짧은 단어로 검색해 보세요.' + (chips ? ' 많이 찾는 검색어는 다음과 같습니다.' : ''), chips);
                $summary.textContent = '검색 결과 0건 · ' + data.tookMs + 'ms';
            } else {
                renderResult(data);
            }
            setTimeout(loadPopular, 400); // 로그는 비동기 저장이라 약간 대기
        } catch (e) {
            if (seq !== searchSeq) return;
            if (e.auth) {
                const box = el('div');
                const input = el('input');
                input.type = 'text';
                input.placeholder = 'API 키 (sk_...)';
                input.style.cssText = 'padding:10px 14px;border:1px solid var(--line);border-radius:999px;margin-right:8px;min-width:260px';
                const save = el('button', 'retry', '저장하고 다시 검색');
                save.type = 'button';
                save.addEventListener('click', function () {
                    try { localStorage.setItem('search.apiKey', input.value.trim()); } catch (x) { /* 무시 */ }
                    search(keyword);
                });
                box.append(input, save);
                showState('error', 'API 키가 필요합니다', '이 서버는 검색에 API 키를 요구합니다. 발급받은 키를 입력하세요.', box);
                return;
            }
            const retry = el('button', 'retry', '다시 검색');
            retry.type = 'button';
            retry.addEventListener('click', function () { search(keyword); });
            showState('error', '검색하지 못했습니다', '서버에 연결할 수 없거나 응답이 늦습니다. (' + e.message + ')', retry);
        } finally {
            if (seq === searchSeq) $searchBtn.disabled = false;
        }
    }

    // 검색 실행: 입력창 갱신 + URL 기록 + 최근 검색어 저장
    function run(keyword, skipHistory, page) {
        keyword = (keyword || '').trim();
        if (!keyword) return;
        clearTimeout(debounceTimer);
        suggestSeq++;
        hideSuggest();
        $q.value = keyword;
        syncClear();
        if (skipHistory) filtersFromUrl(); else filters = {};
        if (!skipHistory) history.pushState(null, '', urlFor(keyword, 1));
        saveRecent(keyword);
        renderRecent();
        search(keyword, page);
    }

    $form.addEventListener('submit', function (e) {
        e.preventDefault();
        run($q.value);
    });

    window.addEventListener('popstate', function () {
        const k = new URLSearchParams(location.search).get('q');
        if (k) { $q.value = k; syncClear(); filtersFromUrl(); search(k, pageParam()); } else { $q.value = ''; syncClear(); showHome(false); }
    });

    // ---------- 인기 검색어 ----------
    async function loadPopular() {
        try {
            const list = await getJson(api('/search/popular') + '?days=7&size=10');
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

    // ---------- 인덱스 선택 ----------
    $indexSel.addEventListener('change', function () {
        indexName = $indexSel.value;
        filters = {};
        history.pushState(null, '', '?index=' + encodeURIComponent(indexName));
        $q.value = '';
        syncClear();
        showHome(false);
        renderRecent();
        loadPopular();
        $q.focus();
    });

    async function loadIndexes() {
        try {
            const list = await getJson('/api/indexes');
            if (list.length < 2) return;
            list.forEach(function (d) {
                const o = el('option', null, d.label || d.name);
                o.value = d.name;
                $indexSel.appendChild(o);
            });
            if (!indexName) indexName = (list.find(function (d) { return d.defaultIndex; }) || list[0]).name;
            $indexSel.value = indexName;
            $indexSel.hidden = false;
        } catch (e) { /* 목록을 못 불러오면 기본 인덱스로 동작 */ }
    }

    // ---------- 시작 ----------
    (async function () {
        await loadIndexes();
        renderRecent();
        loadPopular();
        const initial = new URLSearchParams(location.search).get('q');
        if (initial) run(initial, true, pageParam());
        syncClear();
    })();
})();
