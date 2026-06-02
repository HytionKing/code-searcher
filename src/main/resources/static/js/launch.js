async function loadRepoOptions() {
    const list = await api.get('/api/repos');
    const sel = document.getElementById('repoSelect');
    sel.innerHTML = '<option value="">-- 请选择 --</option>' +
        list.map(r => `<option value="${r.id}">${esc(r.name)}</option>`).join('');
}

function onRepoChange() {
    document.getElementById('branchList').innerHTML = '';
}

async function loadBranches() {
    const repoId = document.getElementById('repoSelect').value;
    if (!repoId) { alert('请先选择仓库'); return; }
    const list = document.getElementById('branchList');
    list.innerHTML = '加载中...';
    const r = await api.get('/api/repos/' + repoId + '/branches');
    if (!r.success) {
        list.innerHTML = '<div class="alert error">' + esc(r.message) + '</div>';
        return;
    }
    list.innerHTML = r.branches.map(b =>
        `<label><input type="checkbox" name="branch" value="${esc(b)}"/>${esc(b)}</label>`
    ).join('');
}

async function submitTask() {
    const repoId = document.getElementById('repoSelect').value;
    if (!repoId) { alert('请先选择仓库'); return; }
    const branches = Array.from(document.querySelectorAll('input[name=branch]:checked')).map(el => el.value);
    if (branches.length === 0) { alert('请至少选择一个分支'); return; }
    const modulesStr = document.getElementById('moduleInput').value.trim();
    const modules = modulesStr ? modulesStr.split(',').map(s => s.trim()).filter(Boolean) : [];
    const msg = document.getElementById('launchMsg');
    msg.innerHTML = '<div class="alert info">提交中...</div>';
    const r = await api.post('/api/tasks', { repoId: Number(repoId), branches, modules });
    if (r.success) {
        msg.innerHTML = '<div class="alert success">已创建任务 #' + r.taskId + '，<a href="/tasks/detail?id=' + r.taskId + '">查看详情</a></div>';
    } else {
        msg.innerHTML = '<div class="alert error">创建失败</div>';
    }
}

loadRepoOptions();
