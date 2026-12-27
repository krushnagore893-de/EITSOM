(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'departments',
    title: 'Department Management',
    subtitle: 'Organizational units, leads, headcount & asset ownership',
    requireStaff: true,
  });
  if (!ctx) return;

  var users = [];
  var DEPTS = [];
  if (ctx.isAdmin) document.getElementById('btn-new-dept').classList.remove('hidden');
  await EITSOM.api.get('/users').then(function (r) { users = r.data || []; }).catch(function () {});

  async function load() {
    var grid = document.getElementById('dept-grid');
    try {
      var res = await EITSOM.api.get('/departments');
      DEPTS = res.data || [];
      if (!DEPTS.length) {
        grid.innerHTML = '<div class="card"><div class="empty-state"><h3>No departments found</h3></div></div>';
        return;
      }
      grid.innerHTML = DEPTS.map(function (d) {
        return '<div class="card"><div class="card-body">' +
          '<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;"><span class="badge blue mono">' + EITSOM.esc(d.code) + '</span><span style="font-size:12px;color:var(--text-muted);">' + (d.managerName ? 'Lead: ' + EITSOM.esc(d.managerName) : 'No lead') + '</span></div>' +
          '<h3 style="margin:0 0 6px;font-size:16px;">' + EITSOM.esc(d.name) + '</h3>' +
          '<p style="margin:0 0 14px;font-size:13px;color:var(--text-secondary);min-height:38px;">' + EITSOM.esc(d.description || 'No description provided.') + '</p>' +
          '<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px;padding:10px 0;border-top:1px solid var(--border);border-bottom:1px solid var(--border);margin-bottom:12px;text-align:center;">' +
            '<div><div style="font-weight:800;font-size:16px;">' + (d.userCount || 0) + '</div><div style="font-size:11px;color:var(--text-muted);">Users</div></div>' +
            '<div><div style="font-weight:800;font-size:16px;">' + (d.assetCount || 0) + '</div><div style="font-size:11px;color:var(--text-muted);">Assets</div></div>' +
            '<div><div style="font-weight:800;font-size:16px;">' + (d.ticketCount || 0) + '</div><div style="font-size:11px;color:var(--text-muted);">Tickets</div></div>' +
          '</div>' +
          (ctx.isAdmin ? '<div class="actions-cell"><button type="button" class="btn btn-secondary btn-sm" data-edit="' + d.id + '">Edit</button><button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger);" data-del="' + d.id + '">Delete</button></div>' : '') +
        '</div></div>';
      }).join('');

      grid.querySelectorAll('[data-edit]').forEach(function (b) {
        b.addEventListener('click', function () {
          openForm(DEPTS.find(function (d) { return String(d.id) === b.getAttribute('data-edit'); }));
        });
      });
      grid.querySelectorAll('[data-del]').forEach(function (b) {
        b.addEventListener('click', async function () {
          var d = DEPTS.find(function (x) { return String(x.id) === b.getAttribute('data-del'); });
          if (!d || !window.confirm('Delete department ' + d.name + '?')) return;
          try { await EITSOM.api.del('/departments/' + d.id); EITSOM.toast('Deleted ' + d.name, 'success'); load(); }
          catch (err) { EITSOM.toast(err.message, 'error'); }
        });
      });
    } catch (err) {
      grid.innerHTML = '<div class="card"><div class="empty-state"><h3>Unable to load departments</h3><p>' + EITSOM.esc(err.message) + '</p></div></div>';
    }
  }

  function openForm(dept) {
    var isNew = !dept;
    dept = dept || {};
    var mgrOpts = '<option value="">None</option>' + users.map(function (u) {
      return '<option value="' + u.id + '"' + (dept.managerUserId === u.id ? ' selected' : '') + '>' + EITSOM.esc(u.fullName) + '</option>';
    }).join('');
    EITSOM.showModal({
      title: isNew ? 'Create Department' : 'Edit ' + dept.name,
      body: '<form id="dept-form" novalidate><div class="form-grid">' +
        '<div class="form-group"><label class="form-label">Department Name *</label><input class="input" id="dp-name" value="' + EITSOM.esc(dept.name || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Code *</label><input class="input mono" id="dp-code" value="' + EITSOM.esc(dept.code || '') + '" placeholder="IT-OPS" /><div class="field-error"></div></div>' +
        '<div class="form-group full"><label class="form-label">Department Manager</label><select class="select" id="dp-mgr">' + mgrOpts + '</select></div>' +
        '</div><div class="form-group" style="margin-bottom:0;"><label class="form-label">Description</label><textarea class="textarea" id="dp-desc" rows="3">' + EITSOM.esc(dept.description || '') + '</textarea></div></form>',
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-dept">Save Department</button>',
    });
    document.getElementById('btn-save-dept').addEventListener('click', async function () {
      var nameEl = document.getElementById('dp-name');
      var codeEl = document.getElementById('dp-code');
      EITSOMValidate.clearFormErrors(document.getElementById('dept-form'));
      if (!nameEl.value.trim()) { EITSOMValidate.setFieldError(nameEl, 'Name is required.'); return; }
      if (!codeEl.value.trim()) { EITSOMValidate.setFieldError(codeEl, 'Code is required.'); return; }
      var mgrVal = document.getElementById('dp-mgr').value;
      var payload = {
        name: nameEl.value.trim(),
        code: codeEl.value.trim().toUpperCase(),
        description: document.getElementById('dp-desc').value.trim(),
        managerUserId: mgrVal ? Number(mgrVal) : null,
      };
      try {
        if (isNew) { await EITSOM.api.post('/departments', payload); EITSOM.toast('Department created', 'success'); }
        else { await EITSOM.api.put('/departments/' + dept.id, payload); EITSOM.toast('Department updated', 'success'); }
        EITSOM.closeModal();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  document.getElementById('btn-new-dept').addEventListener('click', function () { openForm(null); });
  load();
})();
