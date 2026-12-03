/*
 * 검색 임베드 위젯. 다른 사이트에 스크립트 한 줄로 검색창 + 자동완성 + 결과를 넣는다.
 *
 *   <div id="search"></div>
 *   <script src="https://검색서버/widget.js" data-index="products" data-target="#search"
 *           data-api-key="sk_..." data-link="/product/{id}"></script>
 *
 * data-index        인덱스 이름 (생략하면 서버 기본 인덱스)
 * data-target       위젯을 넣을 요소의 CSS 선택자 (생략하면 스크립트 바로 뒤)
 * data-api-key      검색 API 키 (서버가 키를 요구할 때). 브라우저에 노출되므로 허용 인덱스를 제한한 키를 쓸 것
 * data-link         결과 클릭 시 이동할 주소 템플릿. {id} 또는 {필드명} 치환. 생략하면 이동하지 않고 이벤트만 발생
 * data-placeholder  검색창 안내 문구
 * data-size         한 번에 보여줄 개수 (기본 10)
 * 결과를 선택하면 위젯 요소에서 'search-select' 이벤트(detail = 문서)가 발생한다.
 * 이 위젯을 쓰는 사이트의 출처는 서버의 SEARCH_CORS_ALLOWED_ORIGINS 에 등록해야 한다.
 */
(function () {
    var script = document.currentScript;
    var base = script ? new URL(script.src).origin : '';

    var CSS = [
        ':host{all:initial;display:block;font-family:"Pretendard","Noto Sans KR","Apple SD Gothic Neo","Malgun Gothic",system-ui,sans-serif;color:#1b1d22}',
        '*{box-sizing:border-box}',
        '.box{position:relative}',
        'form{display:flex;border:2px solid #ff5a1f;border-radius:999px;background:#fff;overflow:hidden}',
        'form:focus-within{box-shadow:0 0 0 4px #fff1ea}',
        'input{flex:1;min-width:0;border:0;padding:11px 16px;font:inherit;font-size:16px;outline:none;background:transparent}',
        'button.go{border:0;background:#ff5a1f;color:#fff;font:inherit;font-weight:800;padding:0 22px;cursor:pointer}',
        'button.go:hover{background:#e04810}',
        'ul{list-style:none;margin:0;padding:0}',
        '.suggest{position:absolute;left:0;right:0;top:calc(100% + 6px);z-index:5;background:#fff;border:1px solid #e6e8ec;border-radius:14px;padding:6px;box-shadow:0 12px 28px rgba(27,29,34,.14)}',
        '.suggest li{padding:9px 12px;border-radius:8px;cursor:pointer;font-size:15px}',
        '.suggest li.on,.suggest li:hover{background:#fff1ea}',
        '.meta{margin:14px 2px 8px;font-size:14px;color:#5b606b}',
        '.meta b{color:#ff5a1f}',
        '.res li{display:flex;flex-direction:column;gap:2px;padding:12px 14px;border:1px solid #e6e8ec;border-radius:12px;background:#fff;margin-bottom:8px;cursor:pointer}',
        '.res li:hover{border-color:#ff5a1f}',
        '.sub{font-size:12.5px;font-weight:700;color:#8b909a}',
        '.t{font-size:16px;font-weight:600}',
        '.d{font-size:13.5px;color:#5b606b;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}',
        '.p{font-size:18px;font-weight:900}',
        '.tag{align-self:flex-start;font-size:12px;font-weight:600;color:#e04810;background:#fff1ea;border-radius:6px;padding:1px 8px;margin-top:2px}',
        'mark{background:#ffe14d;color:inherit;border-radius:3px;padding:0 1px}',
        '.more{display:block;margin:6px auto 0;border:1px solid #e6e8ec;background:#fff;border-radius:999px;padding:9px 26px;font:inherit;font-weight:700;cursor:pointer}',
        '.more:hover{border-color:#ff5a1f;color:#ff5a1f}',
        '.msg{margin:14px 2px;color:#5b606b;font-size:14px}',
        '.msg.err{color:#c62828}'
    ].join('');

    function h(tag, cls, text) {
        var n = document.createElement(tag);
        if (cls) n.className = cls;
        if (text != null) n.textContent = text;
        return n;
    }

    var decoder = document.createElement('textarea');
    function decode(t) { decoder.innerHTML = t; return decoder.value; }
    // 서버가 <mark>만 남기고 이스케이프해서 준다. mark 구간만 나눠 텍스트 노드로 넣는다 (innerHTML 미사용).
    function setMarked(node, fragment, fallback) {
        node.textContent = '';
        if (!fragment) { node.textContent = fallback == null ? '' : String(fallback); return; }
        fragment.split(/(<mark>.*?<\/mark>)/).forEach(function (part) {
            if (!part) return;
            var m = /^<mark>(.*)<\/mark>$/.exec(part);
            if (m) node.appendChild(h('mark', null, decode(m[1])));
            else node.appendChild(document.createTextNode(decode(part)));
        });
    }

    function mount(host, opts) {
        opts = opts || {};
        var root = host.attachShadow({ mode: 'open' });
        var style = document.createElement('style');
        style.textContent = CSS;
        var box = h('div', 'box');
        var form = h('form');
        var input = h('input');
        input.type = 'search';
        input.placeholder = opts.placeholder || '검색어를 입력하세요';
        input.setAttribute('aria-label', '검색어');
        input.autocomplete = 'off';
        var go = h('button', 'go', '검색');
        go.type = 'submit';
        form.append(input, go);
        var suggest = h('ul', 'suggest');
        suggest.hidden = true;
        var out = h('div');
        box.append(form, suggest);
        root.append(style, box, out);

        var size = opts.size || 10;
        var seq = 0, sseq = 0, timer = null, active = -1, names = [];
        var prefix = opts.index ? '/api/indexes/' + encodeURIComponent(opts.index) : '/api';

        function get(path) {
            var headers = opts.apiKey ? { 'X-API-Key': opts.apiKey } : undefined;
            return fetch(base + prefix + path, { headers: headers }).then(function (r) {
                if (r.status === 401 || r.status === 403) throw new Error('API 키가 없거나 허용되지 않습니다.');
                if (!r.ok) throw new Error('검색하지 못했습니다. (HTTP ' + r.status + ')');
                return r.json();
            });
        }

        function hide() { suggest.hidden = true; suggest.textContent = ''; active = -1; names = []; }

        function loadSuggest() {
            var q = input.value.trim();
            if (!q) { hide(); return; }
            var my = ++sseq;
            get('/search/autocomplete?size=6&q=' + encodeURIComponent(q)).then(function (list) {
                if (my !== sseq) return;
                suggest.textContent = '';
                names = list; active = -1;
                if (!list.length) { suggest.hidden = true; return; }
                list.forEach(function (n) {
                    var li = h('li', null, n);
                    li.addEventListener('mousedown', function (e) { e.preventDefault(); run(n); });
                    suggest.appendChild(li);
                });
                suggest.hidden = false;
            }).catch(hide);
        }

        input.addEventListener('input', function () { clearTimeout(timer); timer = setTimeout(loadSuggest, 200); });
        input.addEventListener('blur', function () { setTimeout(hide, 120); });
        input.addEventListener('keydown', function (e) {
            var lis = suggest.querySelectorAll('li');
            if (!lis.length || suggest.hidden) return;
            if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
                e.preventDefault();
                if (active >= 0) lis[active].classList.remove('on');
                active = (active + (e.key === 'ArrowDown' ? 1 : -1) + lis.length) % lis.length;
                lis[active].classList.add('on');
            } else if (e.key === 'Enter' && active >= 0) {
                e.preventDefault();
                run(names[active]);
            } else if (e.key === 'Escape') hide();
        });
        form.addEventListener('submit', function (e) { e.preventDefault(); run(input.value); });

        function fill(tpl, doc) {
            return tpl.replace(/\{(\w+)\}/g, function (_, k) { return encodeURIComponent(doc[k] == null ? '' : doc[k]); });
        }

        function card(doc, roles) {
            var hl = doc._highlight || {};
            var li = h('li');
            var title = doc[roles.title] != null ? String(doc[roles.title]) : String(doc.id);
            if (roles.subtitle && doc[roles.subtitle]) {
                var s = h('div', 'sub');
                setMarked(s, hl[roles.subtitle] && hl[roles.subtitle][0], doc[roles.subtitle]);
                li.appendChild(s);
            }
            var t = h('div', 't');
            setMarked(t, roles.title && hl[roles.title] && hl[roles.title][0], title);
            li.appendChild(t);
            if (roles.body && doc[roles.body]) {
                var d = h('div', 'd');
                setMarked(d, hl[roles.body] && hl[roles.body][0], doc[roles.body]);
                li.appendChild(d);
            }
            if (roles.price && doc[roles.price] != null && doc[roles.price] !== '') {
                li.appendChild(h('div', 'p', Number(doc[roles.price]).toLocaleString('ko-KR') + '원'));
            }
            if (roles.tag && doc[roles.tag]) li.appendChild(h('span', 'tag', String(doc[roles.tag])));
            li.addEventListener('click', function () {
                host.dispatchEvent(new CustomEvent('search-select', { detail: doc, bubbles: true, composed: true }));
                if (opts.link) location.href = fill(opts.link, doc);
            });
            return li;
        }

        function run(keyword) {
            keyword = (keyword || '').trim();
            if (!keyword) return;
            input.value = keyword;
            hide();
            page(keyword, 1, null);
        }

        function page(keyword, p, list) {
            var my = ++seq;
            if (p === 1) { out.textContent = ''; out.appendChild(h('p', 'msg', '검색 중…')); }
            get('/search?size=' + size + '&page=' + p + '&q=' + encodeURIComponent(keyword)).then(function (data) {
                if (my !== seq) return;
                if (p === 1) {
                    out.textContent = '';
                    if (!data.items.length) { out.appendChild(h('p', 'msg', '“' + keyword + '”에 맞는 결과가 없습니다.')); return; }
                    var meta = h('p', 'meta');
                    meta.append(document.createTextNode('검색 결과 '), h('b', null, data.total.toLocaleString('ko-KR') + '건'));
                    list = h('ul', 'res');
                    out.append(meta, list);
                } else {
                    var oldMore = out.querySelector('.more');
                    if (oldMore) oldMore.remove();
                }
                data.items.forEach(function (d) { list.appendChild(card(d, data.roles || {})); });
                if (p * data.size < data.total && p * data.size < 10000) {
                    var more = h('button', 'more', '더보기');
                    more.type = 'button';
                    more.addEventListener('click', function () { more.disabled = true; page(keyword, p + 1, list); });
                    out.appendChild(more);
                }
            }).catch(function (e) {
                if (my !== seq) return;
                out.textContent = '';
                out.appendChild(h('p', 'msg err', e.message));
            });
        }
    }

    function fromScript(s) {
        var d = s.dataset;
        var target = d.target ? document.querySelector(d.target) : null;
        if (!target) {
            target = document.createElement('div');
            s.parentNode.insertBefore(target, s.nextSibling);
        }
        mount(target, {
            index: d.index, apiKey: d.apiKey, link: d.link, placeholder: d.placeholder,
            size: d.size ? parseInt(d.size, 10) : 10
        });
    }

    window.SearchWidget = { mount: mount };
    if (script) {
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', function () { fromScript(script); });
        else fromScript(script);
    }
})();
