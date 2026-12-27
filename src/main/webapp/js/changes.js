(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'changes',
    title: 'Change Management (CAB)',
    subtitle: 'Risk-assessed Requests for Change & maintenance windows',
    requireStaff: true,
  });
  if (!ctx) return;

  var CHANGES = [];

  async function load() {
    var wrap = document.getElementById('changes-table-wrap');
    try {
      var res = await EITSOM.api.get('/changes', {
        search: document.getElementById('filter-search').value.trim(),
        status: document.getElementById('filter-status').value,
        riskLevel: document.getElementById('filter-risk').value,
      });
      CHANGES = res.data || [];
      if (!CHANGES.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No change requests found</h3><p>Submit an RFC for CAB review.</p></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>RFC #</th><th>Title</th><th>Type</th><th>Risk</th><th>Impact</th><th>Status</th><th>Window</th></tr></thead><tbody>' +
        CHANGES.map(function (c) {
          return '<tr class="clickable" data-id="' + c.id + '">' +
            '<td class="mono" style="font-weight:600;color:var(--primary);">' + EITSOM.esc(c.changeNumber) + '</td>' +
            '<td><div class="cell-title">' + EITSOM.esc(c.title) + '</div><div class="cell-sub">by ' + EITSOM.esc(c.requestedByName) + '</div></td>' +
            '<td>' + EITSOM.esc(EITSOM.humanize(c.changeType)) + '</td>' +
            '<td>' + EITSOM.badge(c.riskLevel) + '</td>' +
            '<td>' + EITSOM.badge(c.impact) + '</td>' +
            '<td>' + EITSOM.badge(c.status) + '</td>' +
            '<td style="white-space:nowrap;font-size:12.5px;">' + EITSOM.formatDateTime(c.scheduledStart) + '</td></tr>';
        }).join('') + '</tbody></table>';
      wrap.querySelectorAll('tr[data-id]').forEach(function (tr) {
        tr.addEventListener('click', function () {
          openDetail(CHANGES.find(function (c) { return String(c.id) === tr.getAttribute('data-id'); }));
        });
      });
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load change requests</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
      EITSOM.toast(err.message, 'error');
    }
  }

  function toDatetimeLocal(val) {
    if (!val) return '';
    var d = new Date(val);
    if (Number.isNaN(d.getTime())) return '';
    var pad = function (n) { return String(n).padStart(2, '0'); };
    return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes());
  }

  function openForm(existing) {
    var isNew = !existing;
    var cr = existing || { changeType: 'NORMAL', riskLevel: 'MEDIUM', impact: 'MEDIUM' };
    EITSOM.showModal({
      title: isNew ? 'Submit Request for Change (RFC)' : 'Edit ' + cr.changeNumber,
      size: 'lg',
      body: '<form id="rfc-form" novalidate>' +
        '<div class="form-group"><label class="form-label">Change Title *</label><input class="input" id="cr-title" value="' + EITSOM.esc(cr.title || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-grid">' +
          '<div class="form-group"><label class="form-label">Type</label><select class="select" id="cr-type">' +
            ['STANDARD', 'NORMAL', 'EMERGENCY'].map(function (v) { return '<option value="' + v + '"' + (cr.changeType === v ? ' selected' : '') + '>' + EITSOM.humanize(v) + '</option>'; }).join('') +
          '</select></div>' +
          '<div class="form-group"><label class="form-label">Risk Level</label><select class="select" id="cr-risk">' +
            ['LOW', 'MEDIUM', 'HIGH'].map(function (v) { return '<option value="' + v + '"' + (cr.riskLevel === v ? ' selected' : '') + '>' + EITSOM.humanize(v) + '</option>'; }).join('') +
          '</select></div>' +
          '<div class="form-group"><label class="form-label">Impact</label><select class="select" id="cr-impact">' +
            ['LOW', 'MEDIUM', 'HIGH'].map(function (v) { return '<option value="' + v + '"' + (cr.impact === v ? ' selected' : '') + '>' + EITSOM.humanize(v) + '</option>'; }).join('') +
          '</select></div><div></div>' +
          '<div class="form-group"><label class="form-label">Scheduled Start</label><input class="input" type="datetime-local" id="cr-start" value="' + EITSOM.esc(toDatetimeLocal(cr.scheduledStart)) + '" /></div>' +
          '<div class="form-group"><label class="form-label">Scheduled End</label><input class="input" type="datetime-local" id="cr-end" value="' + EITSOM.esc(toDatetimeLocal(cr.scheduledEnd)) + '" /></div>' +
        '</div>' +
        '<div class="form-group"><label class="form-label">Description *</label><textarea class="textarea" id="cr-desc" rows="3">' + EITSOM.esc(cr.description || '') + '</textarea><div class="field-error"></div></div>' +
        '<div class="form-group" style="margin-bottom:0;"><label class="form-label">Rollback Plan</label><textarea class="textarea" id="cr-rollback" rows="2">' + EITSOM.esc(cr.rollbackPlan || '') + '</textarea></div></form>',
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-rfc">' + (isNew ? 'Submit RFC' : 'Save Changes') + '</button>',
    });
    document.getElementById('btn-save-rfc').addEventListener('click', async function () {
      var titleEl = document.getElementById('cr-title');
      var descEl = document.getElementById('cr-desc');
      EITSOMValidate.clearFormErrors(document.getElementById('rfc-form'));
      if (!titleEl.value.trim()) { EITSOMValidate.setFieldError(titleEl, 'Title is required.'); return; }
      if (!descEl.value.trim()) { EITSOMValidate.setFieldError(descEl, 'Description is required.'); return; }
      var payload = {
        title: titleEl.value.trim(),
        description: descEl.value.trim(),
        changeType: document.getElementById('cr-type').value,
        riskLevel: document.getElementById('cr-risk').value,
        impact: document.getElementById('cr-impact').value,
        scheduledStart: document.getElementById('cr-start').value,
        scheduledEnd: document.getElementById('cr-end').value,
        rollbackPlan: document.getElementById('cr-rollback').value.trim(),
      };
      try {
        if (isNew) {
          await EITSOM.api.post('/changes', payload);
          EITSOM.toast('RFC submitted', 'success');
        } else {
          await EITSOM.api.put('/changes/' + cr.id, payload);
          EITSOM.toast('RFC updated', 'success');
        }
        EITSOM.closeModal();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  function openDetail(c) {
    if (!c) return;
    var cabHtml = ctx.isAdmin
      ? '<div class="meta-box" style="margin-top:14px;"><div style="font-weight:700;margin-bottom:8px;">CAB Approval Decision</div>' +
        '<textarea class="textarea" id="cab-notes" rows="2" placeholder="Approval rationale...">' + EITSOM.esc(c.approvalNotes || '') + '</textarea>' +
        '<div style="display:flex;flex-wrap:wrap;gap:8px;margin-top:10px;">' +
          '<button type="button" class="btn btn-success btn-sm" data-dec="APPROVED">Approve</button>' +
          '<button type="button" class="btn btn-danger btn-sm" data-dec="REJECTED">Reject</button>' +
          '<button type="button" class="btn btn-primary btn-sm" data-dec="IMPLEMENTED">Implemented</button>' +
          '<button type="button" class="btn btn-secondary btn-sm" data-dec="ROLLED_BACK">Rolled Back</button>' +
        '</div></div>'
      : '';
    EITSOM.showModal({
      title: c.changeNumber + ' — ' + c.title,
      size: 'lg',
      body: '<div style="display:flex;flex-wrap:wrap;gap:8px;margin-bottom:14px;">' + EITSOM.badge(c.status) + ' ' + EITSOM.badge(c.changeType) + ' ' + EITSOM.badge(c.riskLevel, 'Risk: ' + EITSOM.humanize(c.riskLevel)) + '</div>' +
        '<div class="kb-content-pre" style="margin-bottom:14px;">' + EITSOM.esc(c.description) + '</div>' +
        (c.rollbackPlan ? '<div class="meta-box" style="margin-bottom:14px;"><strong>Rollback Plan</strong><p style="margin:6px 0 0;font-size:13px;color:var(--text-secondary);">' + EITSOM.esc(c.rollbackPlan) + '</p></div>' : '') +
        '<div class="meta-box" style="font-size:13px;display:grid;grid-template-columns:1fr 1fr;gap:8px;"><div><strong>Requested By:</strong> ' + EITSOM.esc(c.requestedByName) + '</div><div><strong>Approver:</strong> ' + EITSOM.esc(c.approvedByName || 'Pending CAB') + '</div><div><strong>Start:</strong> ' + EITSOM.formatDateTime(c.scheduledStart) + '</div><div><strong>End:</strong> ' + EITSOM.formatDateTime(c.scheduledEnd) + '</div></div>' + cabHtml,
      footer: '<div style="display:flex;justify-content:space-between;width:100%;flex-wrap:wrap;gap:8px;">' +
        '<div style="display:flex;gap:8px;">' +
          '<button type="button" class="btn btn-secondary btn-sm" id="btn-edit-rfc">Edit RFC</button>' +
          (ctx.isAdmin ? '<button type="button" class="btn btn-danger btn-sm" id="btn-del-rfc">Delete RFC</button>' : '') +
        '</div>' +
        '<button type="button" class="btn btn-secondary" data-modal-close>Close</button></div>',
    });
    document.getElementById('btn-edit-rfc').addEventListener('click', function () {
      openForm(c);
    });
    var delRfcBtn = document.getElementById('btn-del-rfc');
    if (delRfcBtn) {
      delRfcBtn.addEventListener('click', async function () {
        if (!window.confirm('Delete change request ' + c.changeNumber + '?')) return;
        try {
          await EITSOM.api.del('/changes/' + c.id);
          EITSOM.closeModal();
          EITSOM.toast('Deleted ' + c.changeNumber, 'success');
          load();
        } catch (err) { EITSOM.toast(err.message, 'error'); }
      });
    }
    document.querySelectorAll('[data-dec]').forEach(function (b) {
      b.addEventListener('click', async function () {
        try {
          await EITSOM.api.post('/changes/' + c.id + '/decision', { decision: b.getAttribute('data-dec'), notes: document.getElementById('cab-notes').value.trim() });
          EITSOM.closeModal(); EITSOM.toast('CAB decision recorded', 'success'); load();
        } catch (err) { EITSOM.toast(err.message, 'error'); }
      });
    });
  }

  document.getElementById('change-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-status').addEventListener('change', load);
  document.getElementById('filter-risk').addEventListener('change', load);
  document.getElementById('btn-new-change').addEventListener('click', function () { openForm(null); });
  load();
})();
