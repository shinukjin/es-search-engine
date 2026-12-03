/* 관리 화면 공통 유틸. 모든 출력은 textContent로 넣어 XSS를 방지한다. */
window.Admin = (function () {
    const INDEX_KEY = 'admin.index';

    function currentIndex() {
        try { return localStorage.getItem(INDEX_KEY) || ''; } catch (e) { return ''; }
    }

    /** 관리 API 호출에 선택한 인덱스를 자동으로 붙인다. (인덱스 목록/정의 API와 이미 index가 있는 경우는 제외) */
    function withIndex(url) {
        const idx = currentIndex();
        if (!idx || url.indexOf('/api/admin/') !== 0 || url.indexOf('/api/admin/indexes') === 0
            || url.indexOf('/api/admin/analyzers') === 0 || /[?&]index=/.test(url)) {
            return url;
        }
        return url + (url.indexOf('?') < 0 ? '?' : '&') + 'index=' + encodeURIComponent(idx);
    }

    async function getJson(url, options) {
        const opts = Object.assign({}, options);
        opts.headers = Object.assign({ 'X-Requested-With': 'admin' }, opts.headers || {});
        const res = await fetch(withIndex(url), opts);
        if (!res.ok) {
            let message = 'HTTP ' + res.status;
            try {
                const body = await res.json();
                if (body && (body.message || body.detail)) message += ' - ' + (body.message || body.detail);
            } catch (ignore) { /* 본문이 JSON이 아니면 상태 코드만 표시 */ }
            throw new Error(message);
        }
        const text = await res.text();
        return text ? JSON.parse(text) : null; // DELETE 등 본문 없는 응답
    }

    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined && text !== null) node.textContent = String(text);
        return node;
    }

    function fmtNumber(n) {
        return Number(n).toLocaleString('ko-KR');
    }

    function fmtBytes(bytes) {
        if (bytes === null || bytes === undefined) return '-';
        const units = ['B', 'KB', 'MB', 'GB', 'TB'];
        let v = Number(bytes);
        let i = 0;
        while (v >= 1024 && i < units.length - 1) { v /= 1024; i++; }
        return (i === 0 ? v : v.toFixed(1)) + ' ' + units[i];
    }

    function fmtDateTime(iso) {
        if (!iso) return '-';
        return String(iso).replace('T', ' ').substring(0, 19);
    }

    function showError(container, message) {
        container.replaceChildren(el('p', 'error', message));
    }

        // 사이드바의 대상 인덱스 선택. 바꾸면 저장 후 화면을 다시 불러온다.
    (async function initIndexPicker() {
        const sel = document.getElementById('adminIndex');
        if (!sel) return;
        try {
            const res = await fetch('/api/admin/indexes');
            const list = await res.json();
            list.forEach(function (d) {
                const o = document.createElement('option');
                o.value = d.name;
                o.textContent = d.label || d.name;
                sel.appendChild(o);
            });
            if (!list.length) {
                const o = document.createElement('option');
                o.textContent = '정의 없음';
                sel.appendChild(o);
                sel.disabled = true;
                return;
            }
            let cur = currentIndex();
            if (!list.some(function (d) { return d.name === cur; })) {
                cur = (list.find(function (d) { return d.defaultIndex; }) || list[0]).name;
                try { localStorage.setItem(INDEX_KEY, cur); } catch (e) { /* 무시 */ }
            }
            sel.value = cur;
            sel.addEventListener('change', function () {
                try { localStorage.setItem(INDEX_KEY, sel.value); } catch (e) { /* 무시 */ }
                location.reload();
            });
        } catch (e) { sel.disabled = true; }
    })();

    return { currentIndex: currentIndex, getJson: getJson, el: el, fmtNumber: fmtNumber, fmtBytes: fmtBytes, fmtDateTime: fmtDateTime, showError: showError };
})();
