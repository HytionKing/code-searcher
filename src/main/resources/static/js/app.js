window.api = {
    get: (url) => fetch(url).then(r => r.json()),
    post: (url, body) => fetch(url, { method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body) }).then(r => r.json()),
    del: (url) => fetch(url, { method: 'DELETE' }).then(r => r.json()),
};
window.esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
