(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'kb',
    title: 'Knowledge Base',
    subtitle: 'Self-service IT guides, SOPs, and troubleshooting playbooks',
  });
  if (!ctx) return;

  var ARTICLES = [];
  var CATS = ['HARDWARE', 'SOFTWARE', 'NETWORK', 'ACCESS', 'EMAIL', 'SECURITY', 'CLOUD', 'POLICY'];
  if (ctx.isStaff) document.getElementById('btn-new-kb').classList.remove('hidden');

  async function load() {
    var grid = document.getElementById('kb-grid');
    try {
      var res = await EITSOM.api.get('/kb', {
        search: document.getElementById('filter-search').value.trim(),
        category: document.getElementById('filter-category').value,
      });
      ARTICLES = res.data || [];
      if (!ARTICLES.length) {
        grid.innerHTML = '<div class="card" style="grid-column:1/-1;"><div class="empty-state"><h3>No articles found</h3><p>Try a different search keyword or category.</p></div></div>';
        return;
      }
      grid.innerHTML = ARTICLES.map(function (a) {
        return '<div class="kb-card" data-id="' + a.id + '">' +
          '<div style="display:flex;justify-content:space-between;align-items:center;"><span class="mono" style="font-weight:600;color:var(--primary);">' + EITSOM.esc(a.articleCode) + '</span>' +
          '<div style="display:flex;gap:6px;">' + EITSOM.badge(a.category) + (a.status !== 'PUBLISHED' ? ' ' + EITSOM.badge(a.status) : '') + '</div></div>' +
          '<div style="font-weight:700;font-size:15px;color:var(--text);">' + EITSOM.esc(a.title) + '</div>' +
          '<div style="font-size:13px;color:var(--text-secondary);flex:1;">' + EITSOM.esc(a.summary || (a.content || '').slice(0, 120) + '...') + '</div>' +
          '<div style="display:flex;justify-content:space-between;font-size:12px;color:var(--text-muted);border-top:1px solid var(--border);padding-top:10px;"><span>' + (a.viewsCount || 0) + ' views</span><span>' + (a.helpfulCount || 0) + ' helpful</span></div>' +
        '</div>';
      }).join('');
      grid.querySelectorAll('.kb-card').forEach(function (card) {
        card.addEventListener('click', function () { openArticle(card.getAttribute('data-id')); });
      });
    } catch (err) {
      grid.innerHTML = '<div class="card" style="grid-column:1/-1;"><div class="empty-state"><h3>Unable to load knowledge base</h3><p>' + EITSOM.esc(err.message) + '</p></div></div>';
      EITSOM.toast(err.message, 'error');
    }
  }

  async function openArticle(id, skipViewIncrement) {
    try {
      var res = await EITSOM.api.get('/kb/' + id, skipViewIncrement ? { noView: 'true' } : undefined);
      var a = res.data;
      var tagsHtml = a.tags
        ? '<div style="margin-top:14px;display:flex;gap:6px;flex-wrap:wrap;">' + a.tags.split(',').map(function (t) { return '<span class="badge gray">#' + EITSOM.esc(t.trim()) + '</span>'; }).join('') + '</div>'
        : '';
      var footer = '<div style="display:flex;justify-content:space-between;width:100%;flex-wrap:wrap;gap:8px;"><div style="display:flex;gap:8px;">' +
        '<button type="button" class="btn btn-success btn-sm" id="btn-kb-helpful">Helpful (' + (a.helpfulCount || 0) + ')</button>' +
        (ctx.isStaff ? '<button type="button" class="btn btn-secondary btn-sm" id="btn-kb-edit">Edit</button>' : '') +
        (ctx.isAdmin ? '<button type="button" class="btn btn-danger btn-sm" id="btn-kb-del">Delete</button>' : '') +
        '</div><button type="button" class="btn btn-secondary" data-modal-close>Close</button></div>';

      EITSOM.showModal({
        title: a.articleCode + ' — ' + a.title,
        size: 'lg',
        body: '<div style="display:flex;flex-wrap:wrap;gap:8px;margin-bottom:12px;align-items:center;">' + EITSOM.badge(a.category) + ' ' + EITSOM.badge(a.status) +
          '<span style="font-size:12.5px;color:var(--text-muted);">By ' + EITSOM.esc(a.authorName) + ' &bull; Updated ' + EITSOM.formatDate(a.updatedAt) + ' &bull; ' + (a.viewsCount || 0) + ' views</span></div>' +
          (a.summary ? '<p style="font-size:14px;font-weight:500;margin-top:0;">' + EITSOM.esc(a.summary) + '</p>' : '') +
          '<div class="kb-content-pre">' + EITSOM.esc(a.content) + '</div>' + tagsHtml,
        footer: footer,
      });

      document.getElementById('btn-kb-helpful').addEventListener('click', async function () {
        try { await EITSOM.api.post('/kb/' + a.id + '/helpful', {}); EITSOM.toast('Thanks for your feedback!', 'success'); load(); openArticle(a.id, true); }
        catch (err) { EITSOM.toast(err.message, 'error'); }
      });
      var editBtn = document.getElementById('btn-kb-edit');
      if (editBtn) editBtn.addEventListener('click', function () { openForm(a); });
      var delBtn = document.getElementById('btn-kb-del');
      if (delBtn) delBtn.addEventListener('click', async function () {
        if (!window.confirm('Delete article ' + a.articleCode + '?')) return;
        try { await EITSOM.api.del('/kb/' + a.id); EITSOM.closeModal(); EITSOM.toast('Article deleted', 'success'); load(); }
        catch (err) { EITSOM.toast(err.message, 'error'); }
      });
    } catch (err) { EITSOM.toast(err.message, 'error'); }
  }

  function openForm(article) {
    var isNew = !article;
    article = article || { category: 'SOFTWARE', status: 'PUBLISHED' };
    EITSOM.showModal({
      title: isNew ? 'Create Knowledge Article' : 'Edit ' + article.articleCode,
      size: 'lg',
      body: '<form id="kb-form" novalidate>' +
        '<div class="form-group"><label class="form-label">Title *</label><input class="input" id="kb-title" value="' + EITSOM.esc(article.title || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-grid"><div class="form-group"><label class="form-label">Category</label><select class="select" id="kb-cat">' + CATS.map(function (c) { return '<option value="' + c + '"' + (article.category === c ? ' selected' : '') + '>' + EITSOM.humanize(c) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Status</label><select class="select" id="kb-status">' + ['PUBLISHED', 'DRAFT', 'ARCHIVED'].map(function (s) { return '<option value="' + s + '"' + (article.status === s ? ' selected' : '') + '>' + EITSOM.humanize(s) + '</option>'; }).join('') + '</select></div></div>' +
        '<div class="form-group"><label class="form-label">Summary</label><input class="input" id="kb-summary" value="' + EITSOM.esc(article.summary || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Content *</label><textarea class="textarea" id="kb-content" rows="7">' + EITSOM.esc(article.content || '') + '</textarea><div class="field-error"></div></div>' +
        '<div class="form-group" style="margin-bottom:0;"><label class="form-label">Tags (comma-separated)</label><input class="input" id="kb-tags" value="' + EITSOM.esc(article.tags || '') + '" /></div></form>',
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-kb">Save Article</button>',
    });
    document.getElementById('btn-save-kb').addEventListener('click', async function () {
      var titleEl = document.getElementById('kb-title');
      var contentEl = document.getElementById('kb-content');
      EITSOMValidate.clearFormErrors(document.getElementById('kb-form'));
      if (!titleEl.value.trim()) { EITSOMValidate.setFieldError(titleEl, 'Title is required.'); return; }
      if (!contentEl.value.trim()) { EITSOMValidate.setFieldError(contentEl, 'Content is required.'); return; }
      var payload = {
        title: titleEl.value.trim(),
        category: document.getElementById('kb-cat').value,
        status: document.getElementById('kb-status').value,
        summary: document.getElementById('kb-summary').value.trim(),
        content: contentEl.value,
        tags: document.getElementById('kb-tags').value.trim(),
      };
      try {
        if (isNew) { await EITSOM.api.post('/kb', payload); EITSOM.toast('Article published', 'success'); }
        else { await EITSOM.api.put('/kb/' + article.id, payload); EITSOM.toast('Article updated', 'success'); }
        EITSOM.closeModal();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  document.getElementById('kb-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-category').addEventListener('change', load);
  document.getElementById('btn-new-kb').addEventListener('click', function () { openForm(null); });
  load();
})();
