/* 관리 화면 공통 유틸. 모든 출력은 textContent로 넣어 XSS를 방지한다. */
window.Admin = (function () {
    async function getJson(url, options) {
        const res = await fetch(url, options);
        if (!res.ok) {
            let message = 'HTTP ' + res.status;
            try {
                const body = await res.json();
                if (body && (body.message || body.detail)) message += ' - ' + (body.message || body.detail);
            } catch (ignore) { /* 본문이 JSON이 아니면 상태 코드만 표시 */ }
            throw new Error(message);
        }
        return res.json();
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

    return { getJson: getJson, el: el, fmtNumber: fmtNumber, fmtBytes: fmtBytes, fmtDateTime: fmtDateTime, showError: showError };
})();
