(function () {
    const A = window.Admin;
    const $rules = document.getElementById('rules');
    const $count = document.getElementById('count');
    const $status = document.getElementById('status');
    const $msg = document.getElementById('msg');
    const $save = document.getElementById('saveBtn');

    function lines() {
        return $rules.value.split('\n');
    }

    function updateCount() {
        const n = lines().filter(function (l) { const t = l.trim(); return t && t.charAt(0) !== '#'; }).length;
        $count.textContent = '(' + n + '개)';
    }

    async function load() {
        try {
            const data = await A.getJson('/api/admin/synonyms');
            $rules.value = (data.rules || []).join('\n');
            updateCount();
        } catch (e) {
            A.showError($msg, '불러오지 못했습니다. ' + e.message);
        }
    }

    $rules.addEventListener('input', updateCount);

    $save.addEventListener('click', async function () {
        $save.disabled = true;
        $status.textContent = '저장 중…';
        $msg.replaceChildren();
        try {
            const data = await A.getJson('/api/admin/synonyms', {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ rules: lines() })
            });
            $rules.value = data.rules.join('\n');
            updateCount();
            $status.textContent = '저장했습니다. (' + new Date().toLocaleTimeString('ko-KR') + ')';
        } catch (e) {
            $status.textContent = '';
            A.showError($msg, e.message);
        } finally {
            $save.disabled = false;
        }
    });

    load();
})();
