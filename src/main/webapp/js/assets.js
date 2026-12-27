(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'assets',
    title: 'IT Asset Management (CMDB)',
    subtitle: 'Laptops, desktops, monitors, keyboards, mice, printers & licenses',
  });
  if (!ctx) return;

  var employees = [];
  var users = [];
  var departments = [];
  if (ctx.isStaff) {
    document.getElementById('btn-new-asset').classList.remove('hidden');
    await Promise.all([
      EITSOM.api.get('/users').then(function (r) { users = r.data || []; }).catch(function () {}),
      EITSOM.api.get('/departments').then(function (r) { departments = r.data || []; }).catch(function () {}),
      EITSOM.api.get('/employees')
        .then(function (r) { employees = r.data || []; })
        .catch(function (err) {
          EITSOM.toast(err.message || 'Unable to load employees list', 'error');
        }),
    ]);
    if (!employees.length && users.length) {
      employees = users.map(function (u) {
        return {
          id: u.id,
          userId: u.id,
          employeeCode: 'EMP-' + String(u.id).padStart(4, '0'),
          fullName: u.fullName,
          departmentName: u.departmentName,
        };
      });
    }
  }

  var ASSETS = [];
  var TYPES = ['LAPTOP', 'DESKTOP', 'MONITOR', 'KEYBOARD', 'MOUSE', 'PRINTER', 'SERVER', 'NETWORK', 'MOBILE', 'LICENSE', 'PERIPHERAL'];
  var STATUSES = ['IN_STOCK', 'ASSIGNED', 'MAINTENANCE', 'RETIRED'];

  async function load() {
    var wrap = document.getElementById('assets-table-wrap');
    wrap.innerHTML = '<div class="spinner-center"><div class="spinner"></div> Loading assets...</div>';
    try {
      var res = await EITSOM.api.get('/assets', {
        search: document.getElementById('filter-search').value.trim(),
        type: document.getElementById('filter-type').value,
        status: document.getElementById('filter-status').value,
      });
      ASSETS = res.data || [];
      if (!ASSETS.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No IT assets found</h3><p>' + (ctx.isStaff ? 'Add laptops, desktops, monitors, keyboards, mice, or printers.' : 'No assets are currently assigned to you.') + '</p></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>Asset Tag</th><th>Asset / Model</th><th>Type</th><th>Status</th><th>Assigned To</th><th>Warranty</th><th>Cost</th><th>Actions</th></tr></thead><tbody>' +
        ASSETS.map(function (a) {
          var actions = ctx.isStaff
            ? '<td><div class="actions-cell">' +
              (a.assignedTo
                ? '<button type="button" class="btn btn-secondary btn-sm" data-unassign="' + a.id + '">Unassign</button>'
                : '<button type="button" class="btn btn-primary btn-sm" data-assign="' + a.id + '">Assign</button>') +
              '<button type="button" class="btn btn-ghost btn-sm" data-history="' + a.id + '" title="History">History</button>' +
              '<button type="button" class="btn btn-ghost btn-sm" data-edit="' + a.id + '">Edit</button>' +
              (ctx.isAdmin ? '<button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger);" data-del="' + a.id + '">Del</button>' : '') +
              '</div></td>'
            : '<td><div class="actions-cell"><button type="button" class="btn btn-ghost btn-sm" data-history="' + a.id + '" title="History">History</button></div></td>';
          return '<tr>' +
            '<td class="mono" style="font-weight:600;">' + EITSOM.esc(a.assetTag) + '</td>' +
            '<td><div class="cell-title">' + EITSOM.esc(a.name) + '</div><div class="cell-sub">' + EITSOM.esc([a.manufacturer, a.model].filter(Boolean).join(' ') || '—') + (a.serialNumber ? ' &middot; SN: ' + EITSOM.esc(a.serialNumber) : '') + '</div></td>' +
            '<td>' + EITSOM.esc(EITSOM.humanize(a.assetType)) + '</td>' +
            '<td>' + EITSOM.badge(a.status) + '</td>' +
            '<td><div>' + (a.assignedToName ? EITSOM.esc(a.assignedToName) : '<span style="color:var(--text-muted);">Unassigned</span>') + '</div><div class="cell-sub">' + EITSOM.esc(a.departmentName || a.location || '') + '</div></td>' +
            '<td style="white-space:nowrap;font-size:12.5px;">' + EITSOM.formatDate(a.warrantyExpiry) + '</td>' +
            '<td class="mono">' + EITSOM.formatCurrency(a.cost) + '</td>' + actions + '</tr>';
        }).join('') + '</tbody></table>';

      wrap.querySelectorAll('[data-assign]').forEach(function (b) { b.addEventListener('click', function () { openAssign(findAsset(b.getAttribute('data-assign'))); }); });
      wrap.querySelectorAll('[data-unassign]').forEach(function (b) { b.addEventListener('click', function () { openUnassign(findAsset(b.getAttribute('data-unassign'))); }); });
      wrap.querySelectorAll('[data-history]').forEach(function (b) { b.addEventListener('click', function () { openHistory(findAsset(b.getAttribute('data-history'))); }); });
      wrap.querySelectorAll('[data-edit]').forEach(function (b) { b.addEventListener('click', function () { openForm(findAsset(b.getAttribute('data-edit'))); }); });
      wrap.querySelectorAll('[data-del]').forEach(function (b) {
        b.addEventListener('click', async function () {
          var a = findAsset(b.getAttribute('data-del'));
          if (!a || !window.confirm('Delete asset ' + a.assetTag + '?')) return;
          try { await EITSOM.api.del('/assets/' + a.id); EITSOM.toast('Deleted ' + a.assetTag, 'success'); load(); }
          catch (err) { EITSOM.toast(err.message, 'error'); }
        });
      });
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load assets</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
      EITSOM.toast(err.message, 'error');
    }
  }

  function findAsset(id) { return ASSETS.find(function (a) { return String(a.id) === String(id); }); }

  function openForm(asset) {
    var isNew = !asset;
    asset = asset || { assetType: 'LAPTOP', status: 'IN_STOCK' };
    var body =
      '<form id="asset-form" novalidate><div class="form-grid">' +
        '<div class="form-group"><label class="form-label">Asset Tag *</label><input class="input mono" id="as-tag" value="' + EITSOM.esc(asset.assetTag || '') + '" placeholder="AST-MON-002" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Asset Name *</label><input class="input" id="as-name" value="' + EITSOM.esc(asset.name || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Type</label><select class="select" id="as-type">' + TYPES.map(function (t) { return '<option value="' + t + '"' + (asset.assetType === t ? ' selected' : '') + '>' + EITSOM.humanize(t) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Status</label><select class="select" id="as-status">' + STATUSES.map(function (s) { return '<option value="' + s + '"' + (asset.status === s ? ' selected' : '') + '>' + EITSOM.humanize(s) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Manufacturer</label><input class="input" id="as-mfg" value="' + EITSOM.esc(asset.manufacturer || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Model</label><input class="input" id="as-model" value="' + EITSOM.esc(asset.model || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Serial Number</label><input class="input mono" id="as-sn" value="' + EITSOM.esc(asset.serialNumber || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Location</label><input class="input" id="as-loc" value="' + EITSOM.esc(asset.location || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Assigned To</label><select class="select" id="as-user"><option value="">Unassigned</option>' + users.map(function (u) { return '<option value="' + u.id + '"' + (asset.assignedTo === u.id ? ' selected' : '') + '>' + EITSOM.esc(u.fullName) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Department</label><select class="select" id="as-dept"><option value="">None</option>' + departments.map(function (d) { return '<option value="' + d.id + '"' + (asset.departmentId === d.id ? ' selected' : '') + '>' + EITSOM.esc(d.name) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Purchase Date</label><input class="input" type="date" id="as-pdate" value="' + EITSOM.esc((asset.purchaseDate || '').slice(0, 10)) + '" /></div>' +
        '<div class="form-group"><label class="form-label">Warranty Expiry</label><input class="input" type="date" id="as-wdate" value="' + EITSOM.esc((asset.warrantyExpiry || '').slice(0, 10)) + '" /></div>' +
        '<div class="form-group"><label class="form-label">Cost (USD)</label><input class="input" type="number" step="0.01" min="0" id="as-cost" value="' + EITSOM.esc(asset.cost == null ? '' : asset.cost) + '" /></div>' +
        '<div class="form-group full" style="margin-bottom:0;"><label class="form-label">Notes</label><textarea class="textarea" id="as-notes" rows="2">' + EITSOM.esc(asset.notes || '') + '</textarea></div>' +
      '</div></form>';

    EITSOM.showModal({
      title: isNew ? 'Register New IT Asset' : 'Edit ' + asset.assetTag,
      size: 'lg',
      body: body,
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-asset">Save Asset</button>',
    });

    document.getElementById('btn-save-asset').addEventListener('click', async function () {
      var tagEl = document.getElementById('as-tag');
      var nameEl = document.getElementById('as-name');
      EITSOMValidate.setFieldError(tagEl, '');
      EITSOMValidate.setFieldError(nameEl, '');
      if (!tagEl.value.trim()) { EITSOMValidate.setFieldError(tagEl, 'Asset tag is required.'); return; }
      if (!nameEl.value.trim()) { EITSOMValidate.setFieldError(nameEl, 'Asset name is required.'); return; }
      var uVal = document.getElementById('as-user').value;
      var dVal = document.getElementById('as-dept').value;
      var payload = {
        assetTag: tagEl.value.trim(),
        name: nameEl.value.trim(),
        assetType: document.getElementById('as-type').value,
        status: document.getElementById('as-status').value,
        manufacturer: document.getElementById('as-mfg').value.trim(),
        model: document.getElementById('as-model').value.trim(),
        serialNumber: document.getElementById('as-sn').value.trim(),
        location: document.getElementById('as-loc').value.trim(),
        assignedTo: uVal ? Number(uVal) : null,
        departmentId: dVal ? Number(dVal) : null,
        purchaseDate: document.getElementById('as-pdate').value,
        warrantyExpiry: document.getElementById('as-wdate').value,
        cost: document.getElementById('as-cost').value,
        notes: document.getElementById('as-notes').value.trim(),
      };
      try {
        if (isNew) { await EITSOM.api.post('/assets', payload); EITSOM.toast('Asset registered', 'success'); }
        else { await EITSOM.api.put('/assets/' + asset.id, payload); EITSOM.toast('Asset updated', 'success'); }
        EITSOM.closeModal();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  function openAssign(asset) {
    if (!asset) return;
    var opts = '<option value="">Choose an employee...</option>' + employees.map(function (e) {
      return '<option value="' + e.id + '">' + EITSOM.esc(e.employeeCode + ' — ' + e.fullName + ' (' + (e.departmentName || 'No Dept') + ')') + '</option>';
    }).join('');
    EITSOM.showModal({
      title: 'Assign ' + asset.assetTag + ' — ' + asset.name,
      body: '<div class="form-group"><label class="form-label">Select Employee *</label><select class="select" id="ag-emp">' + opts + '</select></div>' +
        '<div class="form-group"><label class="form-label">Condition</label><select class="select" id="ag-cond"><option>New</option><option selected>Good</option><option>Fair</option><option>Refurbished</option></select></div>' +
        '<div class="form-group" style="margin-bottom:0;"><label class="form-label">Notes</label><textarea class="textarea" id="ag-notes" rows="2"></textarea></div>',
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-do-assign">Confirm Assignment</button>',
    });
    document.getElementById('btn-do-assign').addEventListener('click', async function () {
      var empId = document.getElementById('ag-emp').value;
      if (!empId) { EITSOM.toast('Please select an employee', 'error'); return; }
      try {
        await EITSOM.api.post('/assets/' + asset.id + '/assign', {
          employeeId: Number(empId),
          condition: document.getElementById('ag-cond').value,
          notes: document.getElementById('ag-notes').value.trim(),
        });
        EITSOM.closeModal();
        EITSOM.toast('Assigned ' + asset.assetTag, 'success');
        EITSOMLayout.refreshUnread();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  function openUnassign(asset) {
    if (!asset) return;
    EITSOM.showModal({
      title: 'Unassign ' + asset.assetTag,
      body: '<p style="margin-top:0;font-size:13.5px;color:var(--text-secondary);">Currently assigned to <strong>' + EITSOM.esc(asset.assignedToName) + '</strong>.</p>' +
        '<div class="form-grid"><div class="form-group"><label class="form-label">Return Condition</label><select class="select" id="ua-cond"><option selected>Good</option><option>Fair</option><option>Damaged</option></select></div>' +
        '<div class="form-group"><label class="form-label">New Status</label><select class="select" id="ua-status"><option value="IN_STOCK">In Stock</option><option value="MAINTENANCE">Maintenance</option><option value="RETIRED">Retired</option></select></div></div>' +
        '<div class="form-group" style="margin-bottom:0;"><label class="form-label">Return Notes</label><textarea class="textarea" id="ua-notes" rows="2"></textarea></div>',
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-danger" id="btn-do-unassign">Confirm Return</button>',
    });
    document.getElementById('btn-do-unassign').addEventListener('click', async function () {
      try {
        await EITSOM.api.post('/assets/' + asset.id + '/unassign', {
          conditionOnReturn: document.getElementById('ua-cond').value,
          newStatus: document.getElementById('ua-status').value,
          notes: document.getElementById('ua-notes').value.trim(),
        });
        EITSOM.closeModal();
        EITSOM.toast('Unassigned ' + asset.assetTag, 'success');
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  async function openHistory(asset) {
    if (!asset) return;
    try {
      var res = await EITSOM.api.get('/assets/' + asset.id + '/assignments');
      var rows = res.data || [];
      var body = rows.length
        ? '<table class="table"><thead><tr><th>Employee</th><th>Assigned At</th><th>Returned At</th><th>Condition</th><th>Status</th></tr></thead><tbody>' +
          rows.map(function (h) {
            return '<tr><td><div class="cell-title">' + EITSOM.esc(h.employeeName) + '</div><div class="cell-sub mono">' + EITSOM.esc(h.employeeCode) + '</div></td>' +
              '<td style="font-size:12.5px;">' + EITSOM.formatDateTime(h.assignedAt) + '</td>' +
              '<td style="font-size:12.5px;">' + EITSOM.formatDateTime(h.unassignedAt) + '</td>' +
              '<td style="font-size:12.5px;">Out: ' + EITSOM.esc(h.conditionOnAssign || '—') + (h.conditionOnReturn ? ' / In: ' + EITSOM.esc(h.conditionOnReturn) : '') + '</td>' +
              '<td>' + EITSOM.badge(h.status) + '</td></tr>';
          }).join('') + '</tbody></table>'
        : '<div class="empty-state"><h3>No assignment history yet</h3><p>Assignments and returns are recorded automatically in MySQL.</p></div>';
      EITSOM.showModal({ title: 'Assignment History — ' + asset.assetTag, size: 'lg', body: body, footer: '<button type="button" class="btn btn-secondary" data-modal-close>Close</button>' });
    } catch (err) { EITSOM.toast(err.message, 'error'); }
  }

  document.getElementById('asset-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-type').addEventListener('change', load);
  document.getElementById('filter-status').addEventListener('change', load);
  document.getElementById('btn-new-asset').addEventListener('click', function () { openForm(null); });
  load();
})();
