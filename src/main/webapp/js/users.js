(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'users',
    title: 'User Management',
    subtitle: 'Manage login accounts, role-based access control & account status',
    requireAdmin: true,
  });
  if (!ctx) return;

  var departments = [];
  var USERS = [];
  document.getElementById('btn-new-user').classList.remove('hidden');

  await EITSOM.api.get('/departments')
    .then(function (r) { departments = r.data || []; })
    .catch(function () {});

  async function load() {
    var wrap = document.getElementById('user-table-wrap');
    wrap.innerHTML = '<div class="spinner-center"><div class="spinner"></div> Loading user accounts...</div>';
    try {
      var res = await EITSOM.api.get('/users', {
        search: document.getElementById('filter-search').value.trim(),
        role: document.getElementById('filter-role').value,
      });
      USERS = res.data || [];
      var activeCount = USERS.filter(function (u) { return u.active !== false; }).length;
      var adminCount = USERS.filter(function (u) { return u.role === 'ADMIN'; }).length;
      var staffCount = USERS.filter(function (u) { return u.role === 'TECHNICIAN' || u.role === 'AGENT'; }).length;

      document.getElementById('user-kpis').innerHTML =
        '<div class="kpi-card"><div><div class="kpi-label">Total Accounts</div><div class="kpi-value">' + USERS.length + '</div></div><div class="kpi-icon blue">U</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Active Accounts</div><div class="kpi-value">' + activeCount + '</div></div><div class="kpi-icon green">A</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Administrators</div><div class="kpi-value">' + adminCount + '</div></div><div class="kpi-icon purple">R</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Tech / Agents</div><div class="kpi-value">' + staffCount + '</div></div><div class="kpi-icon amber">T</div></div>';

      if (!USERS.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No matching users found</h3><p>Try adjusting your search query or role filter.</p></div>';
        return;
      }

      wrap.innerHTML =
        '<table class="table"><thead><tr><th>User</th><th>Role</th><th>Department</th><th>Phone</th><th>Status</th><th>Last Login</th><th>Actions</th></tr></thead><tbody>' +
        USERS.map(function (u) {
          var isSelf = u.id === ctx.user.id;
          var roleBadgeClass = u.role === 'ADMIN' ? 'purple' : (u.role === 'TECHNICIAN' || u.role === 'AGENT') ? 'blue' : 'gray';
          return '<tr>' +
            '<td><div style="display:flex;align-items:center;gap:10px;"><div class="avatar sm">' + EITSOM.esc(EITSOM.getInitials(u.fullName)) + '</div>' +
            '<div><div class="cell-title">' + EITSOM.esc(u.fullName) + (isSelf ? ' <span class="badge blue" style="font-size:10px;">You</span>' : '') + '</div>' +
            '<div class="cell-sub">' + EITSOM.esc(u.email) + (u.jobTitle ? ' &bull; ' + EITSOM.esc(u.jobTitle) : '') + '</div></div></div></td>' +
            '<td><span class="badge ' + roleBadgeClass + '">' + EITSOM.esc(EITSOM.humanize(u.role)) + '</span></td>' +
            '<td>' + EITSOM.esc(u.departmentName || '—') + '</td>' +
            '<td>' + EITSOM.esc(u.phone || '—') + '</td>' +
            '<td>' + (u.active !== false ? '<span class="badge green">Active</span>' : '<span class="badge red">Inactive</span>') + '</td>' +
            '<td style="font-size:12px;color:var(--text-secondary);">' + (u.lastLoginAt ? EITSOM.formatDateTime(u.lastLoginAt) : 'Never') + '</td>' +
            '<td><div class="actions-cell">' +
              '<button type="button" class="btn btn-secondary btn-sm" data-edit="' + u.id + '">Edit</button>' +
              (!isSelf ? '<button type="button" class="btn btn-ghost btn-sm" data-toggle="' + u.id + '">' + (u.active !== false ? 'Deactivate' : 'Activate') + '</button>' : '') +
            '</div></td>' +
          '</tr>';
        }).join('') + '</tbody></table>';

      wrap.querySelectorAll('[data-edit]').forEach(function (b) {
        b.addEventListener('click', function () {
          openForm(USERS.find(function (u) { return String(u.id) === b.getAttribute('data-edit'); }));
        });
      });

      wrap.querySelectorAll('[data-toggle]').forEach(function (b) {
        b.addEventListener('click', async function () {
          var target = USERS.find(function (u) { return String(u.id) === b.getAttribute('data-toggle'); });
          if (!target) return;
          var nextActive = !(target.active !== false);
          try {
            await EITSOM.api.put('/users/' + target.id, { active: nextActive });
            EITSOM.toast(target.fullName + (nextActive ? ' activated' : ' deactivated'), 'success');
            load();
          } catch (err) {
            EITSOM.toast(err.message, 'error');
          }
        });
      });
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load users</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
    }
  }

  function openForm(user) {
    var isNew = !user;
    user = user || { role: 'EMPLOYEE', active: true };
    var isSelf = !isNew && user.id === ctx.user.id;
    var deptOpts = '<option value="">None</option>' + departments.map(function (d) {
      return '<option value="' + d.id + '"' + (user.departmentId === d.id ? ' selected' : '') + '>' + EITSOM.esc(d.name) + '</option>';
    }).join('');

    var roleValues = ['EMPLOYEE', 'TECHNICIAN', 'ADMIN'];
    if (!isNew && user.role === 'AGENT') {
      roleValues.splice(1, 0, 'AGENT');
    }
    var roleOpts = roleValues.map(function (r) {
      var label = r === 'AGENT' ? 'Agent (Legacy)' : EITSOM.humanize(r);
      return '<option value="' + r + '"' + (user.role === r ? ' selected' : '') + '>' + label + '</option>';
    }).join('');

    var body =
      '<form id="user-form" novalidate><div class="form-grid">' +
        '<div class="form-group"><label class="form-label">Full Name *</label><input class="input" id="u-name" value="' + EITSOM.esc(user.fullName || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Email Address *</label><input class="input" type="email" id="u-email" value="' + EITSOM.esc(user.email || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Role *</label><select class="select" id="u-role">' + roleOpts + '</select></div>' +
        '<div class="form-group"><label class="form-label">Department</label><select class="select" id="u-dept">' + deptOpts + '</select></div>' +
        '<div class="form-group"><label class="form-label">Job Title</label><input class="input" id="u-title" value="' + EITSOM.esc(user.jobTitle || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Phone</label><input class="input" id="u-phone" value="' + EITSOM.esc(user.phone || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">' + (isNew ? 'Password * (min 8 chars)' : 'Reset Password (optional)') + '</label><input class="input" type="password" id="u-pwd" placeholder="' + (isNew ? 'Enter initial password' : 'Leave blank to keep current') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group" style="justify-content:center;"><label style="display:inline-flex;align-items:center;gap:8px;font-weight:600;cursor:pointer;"><input type="checkbox" id="u-active"' + (user.active !== false ? ' checked' : '') + (isSelf ? ' disabled' : '') + ' /> Account Active</label></div>' +
      '</div></form>';

    EITSOM.showModal({
      title: isNew ? 'Add User Account' : 'Edit ' + user.fullName,
      body: body,
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-user">Save User</button>',
    });

    document.getElementById('btn-save-user').addEventListener('click', async function () {
      var form = document.getElementById('user-form');
      EITSOMValidate.clearFormErrors(form);
      var nameEl = document.getElementById('u-name');
      var emailEl = document.getElementById('u-email');
      var pwdEl = document.getElementById('u-pwd');

      var fullName = EITSOMValidate.cleanText(nameEl.value);
      var email = EITSOMValidate.sanitizeEmail(emailEl.value);
      if (fullName.length < 2) {
        EITSOMValidate.setFieldError(nameEl, 'Full name is required.');
        return;
      }
      if (!EITSOMValidate.isValidEmail(email)) {
        EITSOMValidate.setFieldError(emailEl, 'Please enter a valid email address.');
        return;
      }
      if ((isNew && (!pwdEl.value || pwdEl.value.length < 8)) || (!isNew && pwdEl.value && pwdEl.value.length < 8)) {
        EITSOMValidate.setFieldError(pwdEl, 'Password must be at least 8 characters.');
        return;
      }

      var deptVal = document.getElementById('u-dept').value;
      var payload = {
        fullName: fullName,
        email: email,
        role: document.getElementById('u-role').value,
        departmentId: deptVal ? Number(deptVal) : null,
        jobTitle: document.getElementById('u-title').value.trim(),
        phone: document.getElementById('u-phone').value.trim(),
        active: document.getElementById('u-active').checked,
      };
      if (pwdEl.value) {
        payload.password = pwdEl.value;
      }

      try {
        if (isNew) {
          await EITSOM.api.post('/users', payload);
          EITSOM.toast('User account created', 'success');
        } else {
          await EITSOM.api.put('/users/' + user.id, payload);
          EITSOM.toast('User account updated', 'success');
        }
        EITSOM.closeModal();
        load();
      } catch (err) {
        EITSOM.toast(err.message, 'error');
      }
    });
  }

  document.getElementById('user-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-role').addEventListener('change', load);
  document.getElementById('btn-new-user').addEventListener('click', function () { openForm(null); });
  load();
})();
