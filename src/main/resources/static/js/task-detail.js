const taskId = new URLSearchParams(location.search).get('id');
document.getElementById('taskId').textContent = taskId;

let currentLogModuleId = null;

async function loadDetail() {
    const r = await api.get('/api/tasks/' + taskId);
    const t = r.task;
    document.getElementById('taskSummary').innerHTML = `
        <div>仓库：<strong>${esc(t.repoName)}</strong></div>
        <div>分支：${esc(t.branches)}</div>
        <div>指定模块：${esc(t.modules || '(全部)')}</div>
        <div>状态：<span class="status status-${esc(t.status)}">${esc(t.status)}</span> ${esc(t.summary || '')}</div>
        <div>创建：${esc(t.createdAt)}　完成：${esc(t.finishedAt || '-')}</div>
    `;
    const tbody = document.getElementById('moduleTbody');
    tbody.innerHTML = r.modules.map(m => `
        <tr>
            <td>${esc(m.branch)}</td>
            <td>${esc(m.moduleName)}</td>
            <td><span class="status status-${esc(m.status)}">${esc(m.status)}</span></td>
            <td>${m.port || '-'}</td>
            <td>${m.pid || '-'}</td>
            <td>${esc(m.startedAt || '-')}</td>
            <td>${esc(m.finishedAt || '-')}</td>
            <td>${esc(m.keepAliveUntil || '-')}</td>
            <td>${esc(m.errorMessage || '')}</td>
            <td>
                <button onclick="showLog(${m.id}, '${esc(m.branch)}/${esc(m.moduleName)}')">日志</button>
                ${m.status === 'SUCCESS' && m.port ? `<a href="http://localhost:${m.port}" target="_blank">打开</a>` : ''}
                ${m.pid && (m.status === 'SUCCESS' || m.status === 'STARTING') ?
                    `<button class="danger" onclick="stopModule(${m.id})">停止</button>` : ''}
            </td>
        </tr>
    `).join('');
}

async function showLog(moduleId, title) {
    currentLogModuleId = moduleId;
    document.getElementById('logTitle').textContent = title;
    document.getElementById('logModal').classList.remove('hidden');
    refreshLog();
}

async function refreshLog() {
    if (currentLogModuleId == null) return;
    const r = await api.get('/api/tasks/modules/' + currentLogModuleId + '/log');
    const box = document.getElementById('logContent');
    box.textContent = r.content || '(暂无日志)';
    box.scrollTop = box.scrollHeight;
}

function closeLogModal() {
    currentLogModuleId = null;
    document.getElementById('logModal').classList.add('hidden');
}

async function stopModule(id) {
    if (!confirm('确认停止该服务？')) return;
    await fetch('/api/tasks/modules/' + id + '/stop', {method:'POST'});
    loadDetail();
}

loadDetail();
setInterval(loadDetail, 3000);
