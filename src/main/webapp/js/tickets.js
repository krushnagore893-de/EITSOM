(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'tickets',
    title: 'Incidents & Service Requests',
    subtitle: 'Track, triage, assign, and resolve IT tickets with SLA targets',
  });
  if (!ctx) return;

  var agents = [];
  var departments = [];
  var defaultPriority = 'MEDIUM';
  var assigneeFilterEl = document.getElementById('filter-assignee');

  if (ctx.isAdmin) {
    assigneeFilterEl.classList.remove('hidden');
  }

  await Promise.all([
    EITSOM.api.get('/departments').then(function (r) { departments = r.data || []; }).catch(function () {}),
    EITSOM.api.get('/auth/config').then(function (r) {
      if (r && r.data && r.data.defaultPriority) defaultPriority = r.data.defaultPriority;
    }).catch(function () {}),
    ctx.isStaff ? EITSOM.api.get('/users/agents').then(function (r) {
      agents = r.data || [];
      if (ctx.isAdmin) {
        agents.forEach(function (a) {
          var opt = document.createElement('option');
          opt.value = String(a.id);
          opt.textContent = a.fullName;
          assigneeFilterEl.appendChild(opt);
        });
      }
    }).catch(function () {}) : Promise.resolve(),
  ]);

  var paramAssignee = EITSOM.getParam('assigneeId');
  if (paramAssignee && ctx.isAdmin) assigneeFilterEl.value = paramAssignee;

  function getFilters() {
    var sortVal = (document.getElementById('filter-sort').value || 'created:desc').split(':');
    return {
      search: document.getElementById('filter-search').value.trim(),
      status: document.getElementById('filter-status').value,
      priority: document.getElementById('filter-priority').value,
      category: document.getElementById('filter-category').value,
      type: document.getElementById('filter-type').value,
      sortBy: sortVal[0] || 'created',
      sortDir: sortVal[1] || 'desc',
      assigneeId: ctx.isAdmin ? assigneeFilterEl.value : '',
    };
  }

  async function loadTickets() {
    var wrap = document.getElementById('tickets-table-wrap');
    wrap.innerHTML = '<div class="spinner-center"><div class="spinner"></div> Loading tickets...</div>';
    try {
      var res = await EITSOM.api.get('/tickets', getFilters());
      var tickets = res.data || [];
      if (!tickets.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No matching tickets</h3><p>Try clearing filters or create a new IT ticket.</p></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>Ticket #</th><th>Summary</th><th>Related Asset</th><th>Type</th><th>Priority</th><th>Status</th><th>Assignee</th><th>SLA Target</th></tr></thead><tbody>' +
        tickets.map(function (t) {
          var assetCell = t.assetId
            ? '<div class="cell-title" style="font-size:13px;">' + EITSOM.esc(t.assetName || 'Asset #' + t.assetId) + '</div>' +
              '<div class="cell-sub mono">' + EITSOM.esc(t.assetTag || '') + (t.assetType ? ' &middot; ' + EITSOM.esc(EITSOM.humanize(t.assetType)) : '') + '</div>'
            : '<span style="color:var(--text-muted);font-size:12.5px;">None</span>';
          return '<tr class="clickable" data-ticket-id="' + t.id + '">' +
            '<td class="mono" style="font-weight:600;color:var(--primary);">' + EITSOM.esc(t.ticketNumber) + '</td>' +
            '<td><div class="cell-title">' + EITSOM.esc(t.title) + '</div><div class="cell-sub">' + EITSOM.esc(EITSOM.humanize(t.category)) + ' &bull; ' + EITSOM.esc(t.requesterName) + ' &bull; ' + (t.commentCount || 0) + ' comments</div></td>' +
            '<td>' + assetCell + '</td>' +
            '<td>' + EITSOM.badge(t.type) + '</td>' +
            '<td>' + EITSOM.badge(t.priority) + '</td>' +
            '<td>' + EITSOM.badge(t.status) + '</td>' +
            '<td>' + (t.assigneeName ? EITSOM.esc(t.assigneeName) : '<span style="color:var(--text-muted);">Unassigned</span>') + '</td>' +
            '<td style="white-space:nowrap;">' + (t.slaBreached ? '<span class="badge red">Breached</span>' : '<span style="font-size:12.5px;color:var(--text-secondary);">' + EITSOM.formatDateTime(t.dueAt) + '</span>') + '</td>' +
          '</tr>';
        }).join('') + '</tbody></table>';

      wrap.querySelectorAll('tr[data-ticket-id]').forEach(function (tr) {
        tr.addEventListener('click', function () {
          openDetail(tr.getAttribute('data-ticket-id'));
        });
      });
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Error</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
      EITSOM.toast(err.message, 'error');
    }
  }

  async function openCreateModal() {
    var myAssets = [];
    try {
      var assetRes = await EITSOM.api.get('/assets', ctx.isStaff ? {} : { mine: 'true' });
      myAssets = assetRes.data || [];
    } catch (e) {
      myAssets = [];
    }

    var deptOpts = '<option value="">My Department (Default)</option>' + departments.map(function (d) {
      return '<option value="' + d.id + '">' + EITSOM.esc(d.name) + '</option>';
    }).join('');
    var agentOpts = '<option value="">Unassigned</option>' + agents.map(function (a) {
      return '<option value="' + a.id + '">' + EITSOM.esc(a.fullName) + ' (' + EITSOM.humanize(a.role) + ')</option>';
    }).join('');

    var assetFieldHtml;
    if (myAssets.length > 0) {
      var assetOpts = '<option value="">-- Select Assigned Asset (Optional) --</option>' + myAssets.map(function (a) {
        var parts = [
          a.assetTag || ('AST-' + a.id),
          a.name || 'Unnamed Asset',
          EITSOM.humanize(a.assetType),
        ];
        if (a.model) parts.push('Model: ' + a.model);
        if (a.serialNumber) parts.push('SN: ' + a.serialNumber);
        return '<option value="' + a.id + '">' + EITSOM.esc(parts.join(' | ')) + '</option>';
      }).join('');
      assetFieldHtml =
        '<div class="form-group full">' +
          '<label class="form-label" for="tk-asset">Related Asset (Assigned to You)</label>' +
          '<select class="select" id="tk-asset">' + assetOpts + '</select>' +
          '<div id="tk-asset-preview" class="meta-box hidden" style="margin-top:8px;font-size:12.5px;display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:6px;"></div>' +
          '<div class="cell-sub" style="margin-top:4px;">Optional: select an assigned device related to this ticket.</div>' +
        '</div>';
    } else {
      assetFieldHtml =
        '<div class="form-group full">' +
          '<label class="form-label" for="tk-asset">Related Asset</label>' +
          '<select class="select" id="tk-asset" disabled><option value="">No assets assigned. Contact Admin.</option></select>' +
          '<div class="cell-sub" style="margin-top:4px;color:var(--warning);font-weight:600;">No assets assigned. Contact Admin.</div>' +
        '</div>';
    }

    var body =
      '<form id="create-ticket-form" novalidate>' +
        '<div class="form-group"><label class="form-label">Subject / Title *</label><input class="input" id="tk-title" placeholder="e.g., Unable to connect to corporate VPN" /><div class="field-error"></div></div>' +
        '<div class="form-grid">' +
          '<div class="form-group"><label class="form-label">Type</label><select class="select" id="tk-type"><option value="INCIDENT">Incident</option><option value="SERVICE_REQUEST">Service Request</option><option value="PROBLEM">Problem</option></select></div>' +
          '<div class="form-group"><label class="form-label">Category</label><select class="select" id="tk-category"><option value="SOFTWARE">Software</option><option value="HARDWARE">Hardware</option><option value="NETWORK">Network</option><option value="ACCESS">Access</option><option value="EMAIL">Email</option><option value="SECURITY">Security</option><option value="CLOUD">Cloud</option><option value="OTHER">Other</option></select></div>' +
          '<div class="form-group"><label class="form-label">Priority (sets SLA timer)</label><select class="select" id="tk-priority">' +
            ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map(function (p) {
              return '<option value="' + p + '"' + (defaultPriority === p ? ' selected' : '') + '>' + EITSOM.humanize(p) + '</option>';
            }).join('') +
          '</select></div>' +
          '<div class="form-group"><label class="form-label">Department</label><select class="select" id="tk-dept">' + deptOpts + '</select></div>' +
          assetFieldHtml +
          (ctx.isStaff ? '<div class="form-group full"><label class="form-label">Assign Technician</label><select class="select" id="tk-assignee">' + agentOpts + '</select></div>' : '') +
        '</div>' +
        '<div class="form-group" style="margin-bottom:0;"><label class="form-label">Detailed Description *</label><textarea class="textarea" id="tk-desc" rows="4" placeholder="Describe symptoms, error messages, and affected users..."></textarea><div class="field-error"></div></div>' +
      '</form>';

    var footer = '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-submit-ticket">Submit Ticket</button>';
    EITSOM.showModal({ title: 'Create New IT Ticket', body: body, footer: footer });

    var assetSelectEl = document.getElementById('tk-asset');
    var assetPreviewEl = document.getElementById('tk-asset-preview');
    if (assetSelectEl && assetPreviewEl && myAssets.length > 0) {
      assetSelectEl.addEventListener('change', function () {
        var picked = myAssets.find(function (a) { return String(a.id) === String(assetSelectEl.value); });
        if (!picked) {
          assetPreviewEl.classList.add('hidden');
          assetPreviewEl.innerHTML = '';
          return;
        }
        assetPreviewEl.innerHTML =
          '<div><strong>Asset Tag:</strong> <span class="mono">' + EITSOM.esc(picked.assetTag || '—') + '</span></div>' +
          '<div><strong>Type:</strong> ' + EITSOM.esc(EITSOM.humanize(picked.assetType)) + '</div>' +
          '<div><strong>Name:</strong> ' + EITSOM.esc(picked.name || '—') + '</div>' +
          '<div><strong>Model:</strong> ' + EITSOM.esc(picked.model || '—') + '</div>' +
          '<div style="grid-column:1/-1;"><strong>Serial Number:</strong> <span class="mono">' + EITSOM.esc(picked.serialNumber || '—') + '</span></div>';
        assetPreviewEl.classList.remove('hidden');
      });
    }

    document.getElementById('btn-submit-ticket').addEventListener('click', async function () {
      var titleEl = document.getElementById('tk-title');
      var descEl = document.getElementById('tk-desc');
      EITSOMValidate.setFieldError(titleEl, '');
      EITSOMValidate.setFieldError(descEl, '');

      var title = EITSOMValidate.cleanText(titleEl.value);
      var desc = EITSOMValidate.cleanText(descEl.value);
      var bad = false;
      if (title.length < 4) { EITSOMValidate.setFieldError(titleEl, 'Title must be at least 4 characters.'); bad = true; }
      if (!desc) { EITSOMValidate.setFieldError(descEl, 'Description is required.'); bad = true; }
      if (bad) return;

      var deptVal = document.getElementById('tk-dept').value;
      var asgEl = document.getElementById('tk-assignee');
      var asgVal = asgEl ? asgEl.value : '';
      var assetEl = document.getElementById('tk-asset');
      var assetVal = assetEl && !assetEl.disabled ? assetEl.value : '';

      try {
        var res = await EITSOM.api.post('/tickets', {
          title: title,
          description: desc,
          type: document.getElementById('tk-type').value,
          category: document.getElementById('tk-category').value,
          priority: document.getElementById('tk-priority').value,
          departmentId: deptVal ? Number(deptVal) : null,
          assigneeId: asgVal ? Number(asgVal) : null,
          assetId: assetVal ? Number(assetVal) : null,
        });
        EITSOM.closeModal();
        EITSOM.toast(res.message || 'Ticket created', 'success');
        EITSOMLayout.refreshUnread();
        loadTickets();
      } catch (err) {
        EITSOM.toast(err.message, 'error');
      }
    });
  }

  async function openDetail(id) {
    try {
      var res = await EITSOM.api.get('/tickets/' + id);
      var t = res.data;
      var comments = t.comments || [];
      var history = t.history || [];

      var historyHtml = history.length
        ? history.map(function (h) {
            return '<div style="padding:8px 0;border-bottom:1px solid var(--border);font-size:12.5px;">' +
              '<div style="display:flex;justify-content:space-between;gap:8px;flex-wrap:wrap;">' +
                '<span class="badge gray mono" style="font-size:10.5px;">' + EITSOM.esc(h.action) + '</span>' +
                '<span style="color:var(--text-muted);font-size:11.5px;">' + EITSOM.formatDateTime(h.createdAt) + '</span>' +
              '</div>' +
              '<div style="color:var(--text-secondary);margin-top:3px;">' + EITSOM.esc(h.details || '') +
                (h.userName ? ' <span style="color:var(--text-muted);">— ' + EITSOM.esc(h.userName) + '</span>' : '') +
              '</div>' +
            '</div>';
          }).join('')
        : '<p style="color:var(--text-muted);font-size:12.5px;margin:0;">No audit history recorded yet.</p>';

      var commentsHtml = comments.length
        ? comments.map(function (c) {
            return '<div class="comment-card ' + (c.internal ? 'internal' : '') + '">' +
              '<div class="comment-meta"><span><strong style="color:var(--text);">' + EITSOM.esc(c.authorName) + '</strong> ' + EITSOM.badge(c.authorRole) + (c.internal ? ' <span class="badge amber">Internal Note</span>' : '') + '</span><span>' + EITSOM.formatDateTime(c.createdAt) + '</span></div>' +
              '<div class="comment-body">' + EITSOM.esc(c.body) + '</div>' +
            '</div>';
          }).join('')
        : '<p style="color:var(--text-muted);font-size:13px;">No comments yet.</p>';

      var triageHtml = ctx.isStaff
        ? '<div class="meta-box"><div style="font-weight:700;font-size:13.5px;margin-bottom:12px;">Technician Triage Controls</div>' +
            '<div class="form-group"><label class="form-label">Status</label><select class="select" id="ed-status">' +
              ['OPEN', 'IN_PROGRESS', 'PENDING', 'RESOLVED', 'CLOSED'].map(function (s) {
                return '<option value="' + s + '"' + (t.status === s ? ' selected' : '') + '>' + EITSOM.humanize(s) + '</option>';
              }).join('') +
            '</select></div>' +
            '<div class="form-group"><label class="form-label">Priority</label><select class="select" id="ed-priority">' +
              ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map(function (p) {
                return '<option value="' + p + '"' + (t.priority === p ? ' selected' : '') + '>' + EITSOM.humanize(p) + '</option>';
              }).join('') +
            '</select></div>' +
            '<div class="form-group"><label class="form-label">Assignee</label><select class="select" id="ed-assignee"><option value="">Unassigned</option>' +
              agents.map(function (a) {
                return '<option value="' + a.id + '"' + (t.assigneeId === a.id ? ' selected' : '') + '>' + EITSOM.esc(a.fullName) + '</option>';
              }).join('') +
            '</select></div>' +
            '<div class="form-group"><label class="form-label">Resolution Summary</label><textarea class="textarea" id="ed-res" rows="3">' + EITSOM.esc(t.resolutionSummary || '') + '</textarea></div>' +
            '<button type="button" class="btn btn-primary btn-full" id="btn-save-triage">Save Changes</button>' +
          '</div>'
        : '';

      var body =
        '<div class="detail-split">' +
          '<div>' +
            '<div style="display:flex;flex-wrap:wrap;gap:8px;margin-bottom:14px;">' +
              EITSOM.badge(t.type) + ' ' + EITSOM.badge(t.priority) + ' ' + EITSOM.badge(t.status) +
              (t.slaBreached ? ' <span class="badge red">SLA Breached</span>' : '') +
            '</div>' +
            '<div class="kb-content-pre" style="margin-bottom:16px;">' + EITSOM.esc(t.description) + '</div>' +
            (t.resolutionSummary ? '<div class="alert info"><strong>Resolution:</strong> ' + EITSOM.esc(t.resolutionSummary) + '</div>' : '') +
            '<h3 style="margin:0 0 8px;font-size:14.5px;">Activity &amp; Comments (' + comments.length + ')</h3>' +
            '<div class="comment-list">' + commentsHtml + '</div>' +
            '<form id="comment-form" style="margin-top:14px;">' +
              '<textarea class="textarea" id="cm-body" rows="3" placeholder="Write an update or reply..."></textarea>' +
              '<div style="display:flex;justify-content:space-between;align-items:center;margin-top:8px;">' +
                (ctx.isStaff ? '<label style="font-size:12.5px;display:inline-flex;gap:6px;align-items:center;"><input type="checkbox" id="cm-internal" /> Internal note (hidden from employee)</label>' : '<span></span>') +
                '<button type="submit" class="btn btn-primary btn-sm">Post</button>' +
              '</div>' +
            '</form>' +
            '<div style="margin-top:18px;">' +
              '<h3 style="margin:0 0 8px;font-size:14.5px;">Ticket History (' + history.length + ')</h3>' +
              '<div class="meta-box" style="max-height:220px;overflow-y:auto;">' + historyHtml + '</div>' +
            '</div>' +
          '</div>' +
          '<div>' +
            '<div class="meta-box" style="margin-bottom:16px;font-size:13px;display:grid;gap:8px;">' +
              '<div><strong>Requester:</strong> ' + EITSOM.esc(t.requesterName) + '</div>' +
              '<div><strong>Email:</strong> ' + EITSOM.esc(t.requesterEmail) + '</div>' +
              '<div><strong>Department:</strong> ' + EITSOM.esc(t.departmentName || '—') + '</div>' +
              '<div><strong>Category:</strong> ' + EITSOM.esc(EITSOM.humanize(t.category)) + '</div>' +
              '<div><strong>Created:</strong> ' + EITSOM.formatDateTime(t.createdAt) + '</div>' +
              '<div><strong>SLA Due:</strong> ' + EITSOM.formatDateTime(t.dueAt) + '</div>' +
              (t.resolvedAt ? '<div><strong>Resolved:</strong> ' + EITSOM.formatDateTime(t.resolvedAt) + '</div>' : '') +
            '</div>' +
            '<div class="meta-box" style="margin-bottom:16px;font-size:13px;display:grid;gap:6px;">' +
              '<div style="font-weight:700;font-size:13.5px;margin-bottom:2px;">Related Asset</div>' +
              (t.assetId
                ? '<div><strong>Tag:</strong> <span class="mono">' + EITSOM.esc(t.assetTag || '—') + '</span></div>' +
                  '<div><strong>Name:</strong> ' + EITSOM.esc(t.assetName || '—') + '</div>' +
                  '<div><strong>Type:</strong> ' + EITSOM.esc(EITSOM.humanize(t.assetType)) + '</div>' +
                  (t.assetModel ? '<div><strong>Model:</strong> ' + EITSOM.esc(t.assetModel) + '</div>' : '') +
                  (t.assetSerialNumber ? '<div><strong>Serial #:</strong> <span class="mono">' + EITSOM.esc(t.assetSerialNumber) + '</span></div>' : '')
                : '<div style="color:var(--text-muted);">No asset linked to this ticket.</div>') +
            '</div>' + triageHtml +
          '</div>' +
        '</div>';

      var footer = '<div style="display:flex;justify-content:space-between;width:100%;flex-wrap:wrap;gap:8px;">' +
        '<div style="display:flex;gap:8px;">' +
          (ctx.isAdmin ? '<button type="button" class="btn btn-danger btn-sm" id="btn-del-ticket">Delete Ticket</button>' : '') +
          '<button type="button" class="btn btn-secondary btn-sm" id="btn-edit-ticket">Edit Details</button>' +
        '</div>' +
        '<button type="button" class="btn btn-secondary" data-modal-close>Close</button></div>';

      EITSOM.showModal({ title: t.ticketNumber + ' — ' + t.title, size: 'lg', body: body, footer: footer });

      var editTicketBtn = document.getElementById('btn-edit-ticket');
      if (editTicketBtn) {
        editTicketBtn.addEventListener('click', function () {
          openEditTicketModal(t);
        });
      }

      var saveBtn = document.getElementById('btn-save-triage');
      if (saveBtn) {
        saveBtn.addEventListener('click', async function () {
          var asg = document.getElementById('ed-assignee').value;
          try {
            await EITSOM.api.put('/tickets/' + t.id, {
              status: document.getElementById('ed-status').value,
              priority: document.getElementById('ed-priority').value,
              assigneeId: asg ? Number(asg) : null,
              resolutionSummary: document.getElementById('ed-res').value,
            });
            EITSOM.toast('Updated ' + t.ticketNumber, 'success');
            EITSOMLayout.refreshUnread();
            loadTickets();
            openDetail(t.id);
          } catch (err) {
            EITSOM.toast(err.message, 'error');
          }
        });
      }

      document.getElementById('comment-form').addEventListener('submit', async function (e) {
        e.preventDefault();
        var text = document.getElementById('cm-body').value.trim();
        if (!text) return;
        var intEl = document.getElementById('cm-internal');
        try {
          await EITSOM.api.post('/tickets/' + t.id + '/comments', {
            body: text,
            internal: intEl ? intEl.checked : false,
          });
          EITSOM.toast('Comment posted', 'success');
          loadTickets();
          openDetail(t.id);
        } catch (err) {
          EITSOM.toast(err.message, 'error');
        }
      });

      var delBtn = document.getElementById('btn-del-ticket');
      if (delBtn) {
        delBtn.addEventListener('click', async function () {
          if (!window.confirm('Delete ticket ' + t.ticketNumber + '?')) return;
          try {
            await EITSOM.api.del('/tickets/' + t.id);
            EITSOM.closeModal();
            EITSOM.toast('Deleted ' + t.ticketNumber, 'success');
            loadTickets();
          } catch (err) {
            EITSOM.toast(err.message, 'error');
          }
        });
      }
    } catch (err) {
      EITSOM.toast(err.message, 'error');
    }
  }

  async function openEditTicketModal(t) {
    var availableAssets = [];
    if (ctx.isStaff) {
      try {
        var ar = await EITSOM.api.get('/assets');
        availableAssets = ar.data || [];
      } catch (e) {}
    }
    var assetRow = ctx.isStaff
      ? '<div class="form-group full"><label class="form-label">Related Asset</label><select class="select" id="et-asset"><option value="">None</option>' +
        availableAssets.map(function (a) {
          return '<option value="' + a.id + '"' + (t.assetId === a.id ? ' selected' : '') + '>' +
            EITSOM.esc(a.assetTag + ' — ' + a.name + ' (' + EITSOM.humanize(a.assetType) + ')') + '</option>';
        }).join('') + '</select></div>'
      : '';
    var body =
      '<form id="edit-ticket-form" novalidate>' +
        '<div class="form-group"><label class="form-label">Title *</label><input class="input" id="et-title" value="' + EITSOM.esc(t.title || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-grid">' +
          '<div class="form-group"><label class="form-label">Type</label><select class="select" id="et-type">' +
            ['INCIDENT', 'SERVICE_REQUEST', 'PROBLEM'].map(function (x) {
              return '<option value="' + x + '"' + (t.type === x ? ' selected' : '') + '>' + EITSOM.humanize(x) + '</option>';
            }).join('') +
          '</select></div>' +
          '<div class="form-group"><label class="form-label">Category</label><select class="select" id="et-category">' +
            ['SOFTWARE', 'HARDWARE', 'NETWORK', 'ACCESS', 'EMAIL', 'SECURITY', 'CLOUD', 'OTHER'].map(function (c) {
              return '<option value="' + c + '"' + (t.category === c ? ' selected' : '') + '>' + EITSOM.humanize(c) + '</option>';
            }).join('') +
          '</select></div>' +
          assetRow +
        '</div>' +
        '<div class="form-group" style="margin-bottom:0;"><label class="form-label">Description *</label><textarea class="textarea" id="et-desc" rows="4">' + EITSOM.esc(t.description || '') + '</textarea><div class="field-error"></div></div>' +
      '</form>';
    EITSOM.showModal({
      title: 'Edit ' + t.ticketNumber,
      body: body,
      footer: '<button type="button" class="btn btn-secondary" id="btn-back-ticket">Back</button><button type="button" class="btn btn-primary" id="btn-save-edit-ticket">Save Changes</button>',
    });
    document.getElementById('btn-back-ticket').addEventListener('click', function () { openDetail(t.id); });
    document.getElementById('btn-save-edit-ticket').addEventListener('click', async function () {
      var titleEl = document.getElementById('et-title');
      var descEl = document.getElementById('et-desc');
      EITSOMValidate.clearFormErrors(document.getElementById('edit-ticket-form'));
      if (EITSOMValidate.cleanText(titleEl.value).length < 4) { EITSOMValidate.setFieldError(titleEl, 'Title must be at least 4 characters.'); return; }
      if (!EITSOMValidate.cleanText(descEl.value)) { EITSOMValidate.setFieldError(descEl, 'Description is required.'); return; }
      var payload = {
        title: EITSOMValidate.cleanText(titleEl.value),
        description: EITSOMValidate.cleanText(descEl.value),
        type: document.getElementById('et-type').value,
        category: document.getElementById('et-category').value,
      };
      var assetEl = document.getElementById('et-asset');
      if (assetEl) payload.assetId = assetEl.value ? Number(assetEl.value) : null;
      try {
        await EITSOM.api.put('/tickets/' + t.id, payload);
        EITSOM.toast('Updated ' + t.ticketNumber, 'success');
        loadTickets();
        openDetail(t.id);
      } catch (err) {
        EITSOM.toast(err.message, 'error');
      }
    });
  }

  document.getElementById('ticket-filter-form').addEventListener('submit', function (e) { e.preventDefault(); loadTickets(); });
  ['filter-status', 'filter-priority', 'filter-category', 'filter-type', 'filter-sort', 'filter-assignee'].forEach(function (id) {
    document.getElementById(id).addEventListener('change', loadTickets);
  });
  document.getElementById('btn-new-ticket').addEventListener('click', openCreateModal);

  await loadTickets();
  if (EITSOM.getParam('create') === '1') openCreateModal();
  if (EITSOM.getParam('id')) openDetail(EITSOM.getParam('id'));
})();
