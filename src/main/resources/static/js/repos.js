async function loadRepos() {
    const list = await api.get('/api/repos');
    const tbody = document.getElementById('repoTbody');
    tbody.innerHTML = list.map(r => `
        <tr>
            <td>${r.id}</td>
            <td>${esc(r.name)}</td>
            <td>${esc(r.gitlabHost || '')}</td>
            <td>${esc(r.projectPath || '')}</td>
            <td>${esc(r.authType || '')}</td>
            <td>${esc(r.branchPrefix || '')}</td>
            <td>${esc(r.updatedAt || '')}</td>
            <td>
                <button onclick="editRepo(${r.id})">编辑</button>
                <button onclick="testRepo(${r.id})">测试</button>
                <button class="danger" onclick="deleteRepo(${r.id})">删除</button>
            </td>
        </tr>
    `).join('');
}

function openRepoModal() {
    document.getElementById('modalTitle').textContent = '新增仓库';
    document.getElementById('repoForm').reset();
    document.getElementById('repoForm').id.value = '';
    document.getElementById('repoModal').classList.remove('hidden');
}

function closeRepoModal() {
    document.getElementById('repoModal').classList.add('hidden');
}

async function editRepo(id) {
    const r = await api.get('/api/repos/' + id);
    const form = document.getElementById('repoForm');
    form.reset();
    Object.keys(r).forEach(k => {
        if (form[k] !== undefined) {
            if (k === 'accessToken' || k === 'password') {
                form[k].value = '';
                form[k].placeholder = '留空表示不修改';
            } else {
                form[k].value = r[k] == null ? '' : r[k];
            }
        }
    });
    document.getElementById('modalTitle').textContent = '编辑仓库 #' + id;
    document.getElementById('repoModal').classList.remove('hidden');
}

async function deleteRepo(id) {
    if (!confirm('确认删除该仓库？')) return;
    await api.del('/api/repos/' + id);
    loadRepos();
}

async function testRepo(id) {
    const r = await fetch('/api/repos/' + id + '/test', {method:'POST'}).then(x=>x.json());
    alert(r.message || (r.success ? '成功' : '失败'));
}

document.getElementById('repoForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const obj = {};
    fd.forEach((v, k) => { obj[k] = v; });
    if (!obj.id) delete obj.id; else obj.id = Number(obj.id);
    const r = await api.post('/api/repos', obj);
    if (r.success) {
        closeRepoModal();
        loadRepos();
    } else {
        alert('保存失败');
    }
});

loadRepos();
