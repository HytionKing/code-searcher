async function loadTasks() {
    const list = await api.get('/api/tasks');
    const tbody = document.getElementById('taskTbody');
    tbody.innerHTML = list.map(t => `
        <tr>
            <td>${t.id}</td>
            <td>${esc(t.repoName)}</td>
            <td>${esc(t.branches)}</td>
            <td><span class="status status-${esc(t.status)}">${esc(t.status)}</span></td>
            <td>${esc(t.summary || '')}</td>
            <td>${esc(t.createdBy || '')}</td>
            <td>${esc(t.createdAt || '')}</td>
            <td>${esc(t.finishedAt || '')}</td>
            <td>
                <a href="/tasks/detail?id=${t.id}">详情</a>
                <button class="danger" onclick="deleteTask(${t.id})">删除</button>
            </td>
        </tr>
    `).join('');
}

async function deleteTask(id) {
    if (!confirm('确认删除该任务？关联运行中的服务也会被停止。')) return;
    await api.del('/api/tasks/' + id);
    loadTasks();
}

loadTasks();
setInterval(loadTasks, 5000);
