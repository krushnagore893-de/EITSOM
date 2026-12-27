(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'technicians',
    title: 'Technician Management',
    subtitle: 'Support engineer roster, specializations & active ticket workload',
    requireStaff: true,
  });
  if (!ctx) return;

  var departments = [];
  var TECHS = [];
  if (ctx.isAdmin) document.getElementById('btn-new-tech').classList.remove('hidden');
  await EITSOM.api.get('/departments').then(function (r) { departments = r.data || []; }).catch(function () {});

  async function load() {
    var wrap = document.getElementById('tech-table-wrap');
    wrap.innerHTML = '<div class="spinner-center"><div class="spinner"></div> Loading technicians...</div>';
    try {
      var res = await EITSOM.api.get('/technicians', {
        search: document.getElementById('filter-search').value.trim(),
        specialization: document.getElementById('filter-spec').value,
        availability: document.getElementById('filter-avail').value,
      });
      TECHS = res.data || [];
      var active = TECHS.reduce(function (s, t) { return s + (t.activeTickets || 0); }, 0);
      var resolved = TECHS.reduce(function (s, t) { return s + (t.resolvedTickets || 0); }, 0);
      var avail = TECHS.filter(function (t) { return t.availability === 'AVAILABLE'; }).length;

      document.getElementById('tech-kpis').innerHTML =
        '<div class="kpi-card"><div><div class="kpi-label">Total Technicians</div><div class="kpi-value">' + TECHS.length + '</div></div><div class="kpi-icon blue">T</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Available Now</div><div class="kpi-value">' + avail + '</div></div><div class="kpi-icon green">A</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Active Workload</div><div class="kpi-value">' + active + '</div></div><div class="kpi-icon amber">W</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Tickets Resolved</div><div class="kpi-value">' + resolved + '</div></div><div class="kpi-icon purple">R</div></div>';

      if (!TECHS.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No technicians found</h3><p>If migrating from v1, run <span class="mono">database/upgrade_technicians.sql</span> in MySQL Workbench.</p></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>Technician</th><th>Specialization</th><th>Tier</th><th>Availability</th><th>Workload</th><th>Resolved</th><th>Actions</th></tr></thead><tbody>' +
        TECHS.map(function (t) {
          var pct = Math.min(100, Math.round(((t.activeTickets || 0) / Math.max(1, t.maxActiveTickets || 15)) * 100));
          var color = pct >= 85 ? '#dc2626' : pct >= 60 ? '#d97706' : '#059669';
          return '<tr>' +
            '<td><div style="display:flex;align-items:center;gap:10px;"><div class="avatar sm">' + EITSOM.esc(EITSOM.getInitials(t.fullName)) + '</div><div><div class="cell-title">' + EITSOM.esc(t.fullName) + '</div><div class="cell-sub">' + EITSOM.esc(t.employeeCode) + ' &bull; ' + EITSOM.esc(t.departmentName || t.email) + '</div></div></div></td>' +
            '<td>' + EITSOM.esc(EITSOM.humanize(t.specialization)) + '</td>' +
            '<td><span class="badge gray mono">' + EITSOM.esc(t.skillLevel) + '</span></td>' +
            '<td>' + EITSOM.badge(t.availability) + '</td>' +
            '<td><div style="display:flex;align-items:center;gap:10px;"><div class="workload-track"><div class="workload-fill" style="width:' + pct + '%;background:' + color + ';"></div></div><span class="mono" style="font-size:12px;">' + (t.activeTickets || 0) + '/' + (t.maxActiveTickets || 15) + '</span></div></td>' +
            '<td><strong>' + (t.resolvedTickets || 0) + '</strong></td>' +
            '<td><div class="actions-cell">' +
              (ctx.isAdmin || t.userId === ctx.user.id ? '<a class="btn btn-secondary btn-sm" href="tickets.html?assigneeId=' + t.userId + '">View Queue</a>' : '') +
              (ctx.isAdmin ? '<button type="button" class="btn btn-ghost btn-sm" data-edit="' + t.id + '">Edit</button><button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger);" data-del="' + t.id + '">Remove</button>' : '') +
            '</div></td>' +
          '</tr>';
        }).join('') + '</tbody></table>';

      wrap.querySelectorAll('[data-edit]').forEach(function (b) {
        b.addEventListener('click', function () {
          openForm(TECHS.find(function (t) { return String(t.id) === b.getAttribute('data-edit'); }));
        });
      });
      wrap.querySelectorAll('[data-del]').forEach(function (b) {
        b.addEventListener('click', async function () {
          var t = TECHS.find(function (x) { return String(x.id) === b.getAttribute('data-del'); });
          if (!t || !window.confirm('Remove technician ' + t.fullName + ' from the support roster? (Their user account and tickets remain safe.)')) return;
          try {
            await EITSOM.api.del('/technicians/' + t.id);
            EITSOM.toast('Removed ' + t.fullName + ' from roster', 'success');
            load();
          } catch (err) {
            EITSOM.toast(err.message, 'error');
          }
        });
      });
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load technicians</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
    }
  }

  function openForm(tech) {
    var isNew = !tech;
    tech = tech || { specialization: 'GENERAL', skillLevel: 'L2', availability: 'AVAILABLE', maxActiveTickets: 15 };
    var deptOpts = '<option value="">None</option>' + departments.map(function (d) {
      return '<option value="' + d.id + '"' + (tech.departmentId === d.id ? ' selected' : '') + '>' + EITSOM.esc(d.name) + '</option>';
    }).join('');
    var body =
      '<form id="tech-form" novalidate><div class="form-grid">' +
        '<div class="form-group"><label class="form-label">Full Name *</label><input class="input" id="tc-name" value="' + EITSOM.esc(tech.fullName || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Code (auto if blank)</label><input class="input mono" id="tc-code" value="' + EITSOM.esc(tech.employeeCode || '') + '" ' + (isNew ? '' : 'disabled') + ' /></div>' +
        (isNew ? '<div class="form-group"><label class="form-label">Work Email *</label><input class="input" type="email" id="tc-email" /><div class="field-error"></div></div><div class="form-group"><label class="form-label">Initial Password *</label><input class="input" type="password" id="tc-pwd" /><div class="field-error"></div></div>' : '') +
        '<div class="form-group"><label class="form-label">Department</label><select class="select" id="tc-dept">' + deptOpts + '</select></div>' +
        '<div class="form-group"><label class="form-label">Phone</label><input class="input" id="tc-phone" value="' + EITSOM.esc(tech.phone || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Specialization</label><select class="select" id="tc-spec">' + ['HARDWARE', 'SOFTWARE', 'NETWORK', 'SECURITY', 'CLOUD', 'GENERAL'].map(function (s) { return '<option value="' + s + '"' + (tech.specialization === s ? ' selected' : '') + '>' + EITSOM.humanize(s) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Skill Level</label><select class="select" id="tc-level">' + ['L1', 'L2', 'L3'].map(function (l) { return '<option value="' + l + '"' + (tech.skillLevel === l ? ' selected' : '') + '>' + l + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Availability</label><select class="select" id="tc-avail">' + ['AVAILABLE', 'BUSY', 'OFFLINE'].map(function (a) { return '<option value="' + a + '"' + (tech.availability === a ? ' selected' : '') + '>' + EITSOM.humanize(a) + '</option>'; }).join('') + '</select></div>' +
        '<div class="form-group"><label class="form-label">Max Active Tickets</label><input class="input" type="number" min="1" max="100" id="tc-max" value="' + (tech.maxActiveTickets || 15) + '" /></div>' +
        (!isNew ? '<div class="form-group" style="justify-content:center;"><label style="display:inline-flex;align-items:center;gap:8px;font-weight:600;cursor:pointer;"><input type="checkbox" id="tc-active"' + (tech.userActive !== false ? ' checked' : '') + ' /> Account Active</label></div>' : '') +
      '</div></form>';
    EITSOM.showModal({
      title: isNew ? 'Add Technician' : 'Edit ' + tech.fullName,
      body: body,
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-tech">Save Technician</button>',
    });
    document.getElementById('btn-save-tech').addEventListener('click', async function () {
      var nameEl = document.getElementById('tc-name');
      EITSOMValidate.clearFormErrors(document.getElementById('tech-form'));
      if (EITSOMValidate.cleanText(nameEl.value).length < 2) { EITSOMValidate.setFieldError(nameEl, 'Name is required.'); return; }
      var deptVal = document.getElementById('tc-dept').value;
      var payload = {
        fullName: EITSOMValidate.cleanText(nameEl.value),
        departmentId: deptVal ? Number(deptVal) : null,
        phone: document.getElementById('tc-phone').value.trim(),
        specialization: document.getElementById('tc-spec').value,
        skillLevel: document.getElementById('tc-level').value,
        availability: document.getElementById('tc-avail').value,
        maxActiveTickets: Number(document.getElementById('tc-max').value) || 15,
      };
      if (isNew) {
        var emailEl = document.getElementById('tc-email');
        var pwdEl = document.getElementById('tc-pwd');
        var email = EITSOMValidate.sanitizeEmail(emailEl.value);
        if (!EITSOMValidate.isValidEmail(email)) { EITSOMValidate.setFieldError(emailEl, 'Please enter a valid email address.'); return; }
        if (!pwdEl.value || pwdEl.value.length < 8) { EITSOMValidate.setFieldError(pwdEl, 'Password must be at least 8 characters.'); return; }
        payload.employeeCode = document.getElementById('tc-code').value.trim();
        payload.email = email;
        payload.password = pwdEl.value;
      } else {
        var activeEl = document.getElementById('tc-active');
        if (activeEl) payload.userActive = activeEl.checked;
      }
      try {
        if (isNew) { await EITSOM.api.post('/technicians', payload); EITSOM.toast('Technician added', 'success'); }
        else { await EITSOM.api.put('/technicians/' + tech.id, payload); EITSOM.toast('Technician updated', 'success'); }
        EITSOM.closeModal();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  document.getElementById('tech-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-spec').addEventListener('change', load);
  document.getElementById('filter-avail').addEventListener('change', load);
  document.getElementById('btn-new-tech').addEventListener('click', function () { openForm(null); });
  load();
})();
