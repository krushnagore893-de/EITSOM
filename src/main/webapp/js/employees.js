(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'employees',
    title: 'Employee Management',
    subtitle: 'Manage employee records, roles, designations & departments',
    requireStaff: true,
  });
  if (!ctx) return;

  var departments = [];
  var EMPLOYEES = [];
  if (ctx.isAdmin) document.getElementById('btn-new-emp').classList.remove('hidden');

  await EITSOM.api.get('/departments').then(function (r) {
    departments = r.data || [];
    var sel = document.getElementById('filter-dept');
    departments.forEach(function (d) {
      var o = document.createElement('option');
      o.value = String(d.id);
      o.textContent = d.name;
      sel.appendChild(o);
    });
  }).catch(function () {});

  async function load() {
    var wrap = document.getElementById('emp-table-wrap');
    wrap.innerHTML = '<div class="spinner-center"><div class="spinner"></div> Loading employees...</div>';
    try {
      var res = await EITSOM.api.get('/employees', {
        search: document.getElementById('filter-search').value.trim(),
        departmentId: document.getElementById('filter-dept').value,
        status: document.getElementById('filter-status').value,
      });
      EMPLOYEES = res.data || [];
      if (!EMPLOYEES.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No employees found</h3><p>If migrating from v1, run <span class="mono">database/upgrade_v2.sql</span> in MySQL Workbench.</p></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>Emp Code</th><th>Employee</th><th>Department</th><th>Role</th><th>Assets / Tickets</th><th>Status</th><th>Actions</th></tr></thead><tbody>' +
        EMPLOYEES.map(function (emp) {
          return '<tr>' +
            '<td class="mono" style="font-weight:600;color:var(--primary);">' + EITSOM.esc(emp.employeeCode) + '</td>' +
            '<td><div style="display:flex;align-items:center;gap:10px;"><div class="avatar sm">' + EITSOM.esc(EITSOM.getInitials(emp.fullName)) + '</div><div><div class="cell-title">' + EITSOM.esc(emp.fullName) + '</div><div class="cell-sub">' + EITSOM.esc(emp.designation || emp.email) + '</div></div></div></td>' +
            '<td><div>' + EITSOM.esc(emp.departmentName || '—') + '</div><div class="cell-sub">' + EITSOM.esc(emp.officeLocation || '') + '</div></td>' +
            '<td>' + EITSOM.badge(emp.role) + '</td>' +
            '<td style="font-size:12.5px;"><strong>' + (emp.assignedAssetCount || 0) + '</strong> assets &bull; <strong>' + (emp.ticketCount || 0) + '</strong> tickets</td>' +
            '<td>' + EITSOM.badge(emp.employmentStatus) + '</td>' +
            '<td><div class="actions-cell">' +
              '<button type="button" class="btn btn-secondary btn-sm" data-view="' + emp.id + '">View</button>' +
              (ctx.isAdmin ? '<button type="button" class="btn btn-ghost btn-sm" data-edit="' + emp.id + '">Edit</button><button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger);" data-del="' + emp.id + '">Del</button>' : '') +
            '</div></td>' +
          '</tr>';
        }).join('') + '</tbody></table>';

      wrap.querySelectorAll('[data-view]').forEach(function (b) {
        b.addEventListener('click', function () {
          openProfile(EMPLOYEES.find(function (e) { return String(e.id) === b.getAttribute('data-view'); }));
        });
      });

      wrap.querySelectorAll('[data-edit]').forEach(function (b) {
        b.addEventListener('click', function () {
          openForm(EMPLOYEES.find(function (e) { return String(e.id) === b.getAttribute('data-edit'); }));
        });
      });
      wrap.querySelectorAll('[data-del]').forEach(function (b) {
        b.addEventListener('click', async function () {
          var emp = EMPLOYEES.find(function (e) { return String(e.id) === b.getAttribute('data-del'); });
          if (!emp || !window.confirm('Delete employee ' + emp.fullName + '?')) return;
          try { await EITSOM.api.del('/employees/' + emp.id); EITSOM.toast('Deleted ' + emp.employeeCode, 'success'); load(); }
          catch (err) { EITSOM.toast(err.message, 'error'); }
        });
      });
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load employees</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
    }
  }

  function openProfile(emp) {
    if (!emp) return;
    EITSOM.showModal({
      title: emp.employeeCode + ' — ' + emp.fullName,
      body: '<div style="display:flex;align-items:center;gap:14px;margin-bottom:16px;">' +
        '<div class="avatar lg">' + EITSOM.esc(EITSOM.getInitials(emp.fullName)) + '</div>' +
        '<div><div style="font-weight:700;font-size:17px;">' + EITSOM.esc(emp.fullName) + '</div>' +
        '<div style="color:var(--text-secondary);font-size:13px;margin:2px 0 6px;">' + EITSOM.esc(emp.email) + '</div>' +
        '<div style="display:flex;gap:6px;flex-wrap:wrap;">' + EITSOM.badge(emp.role) + ' ' + EITSOM.badge(emp.employmentStatus) + '</div></div></div>' +
        '<div class="meta-box" style="display:grid;grid-template-columns:1fr 1fr;gap:10px;font-size:13px;">' +
          '<div><strong>Employee Code:</strong> <span class="mono">' + EITSOM.esc(emp.employeeCode) + '</span></div>' +
          '<div><strong>Department:</strong> ' + EITSOM.esc(emp.departmentName || '—') + '</div>' +
          '<div><strong>Designation:</strong> ' + EITSOM.esc(emp.designation || '—') + '</div>' +
          '<div><strong>Phone:</strong> ' + EITSOM.esc(emp.phone || '—') + '</div>' +
          '<div><strong>Office Location:</strong> ' + EITSOM.esc(emp.officeLocation || '—') + '</div>' +
          '<div><strong>Hire Date:</strong> ' + EITSOM.formatDate(emp.hireDate) + '</div>' +
          '<div><strong>Assigned Assets:</strong> ' + (emp.assignedAssetCount || 0) + '</div>' +
          '<div><strong>Submitted Tickets:</strong> ' + (emp.ticketCount || 0) + '</div>' +
        '</div>',
      footer: (ctx.isAdmin ? '<button type="button" class="btn btn-primary" id="btn-prof-edit">Edit Employee</button>' : '') +
        '<button type="button" class="btn btn-secondary" data-modal-close>Close</button>',
    });
    var editBtn = document.getElementById('btn-prof-edit');
    if (editBtn) editBtn.addEventListener('click', function () { openForm(emp); });
  }

  function openForm(emp) {
    var isNew = !emp;
    emp = emp || { role: 'EMPLOYEE', employmentStatus: 'ACTIVE' };
    var deptOpts = '<option value="">Unassigned</option>' + departments.map(function (d) {
      return '<option value="' + d.id + '"' + (emp.departmentId === d.id ? ' selected' : '') + '>' + EITSOM.esc(d.name) + '</option>';
    }).join('');
    var body =
      '<form id="emp-form" novalidate><div class="form-grid">' +
        '<div class="form-group"><label class="form-label">Employee Code (auto if blank)</label><input class="input mono" id="em-code" value="' + EITSOM.esc(emp.employeeCode || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Full Name *</label><input class="input" id="em-name" value="' + EITSOM.esc(emp.fullName || '') + '" /><div class="field-error"></div></div>' +
        '<div class="form-group"><label class="form-label">Work Email *</label><input class="input" id="em-email" type="email" value="' + EITSOM.esc(emp.email || '') + '" /><div class="field-error"></div></div>' +
        (isNew ? '<div class="form-group"><label class="form-label">Initial Password *</label><input class="input" id="em-pwd" type="password" placeholder="Min 8 chars" /><div class="field-error"></div></div>' : '') +
        '<div class="form-group"><label class="form-label">Role</label><select class="select" id="em-role"><option value="EMPLOYEE"' + (emp.role === 'EMPLOYEE' ? ' selected' : '') + '>Employee</option><option value="TECHNICIAN"' + (emp.role === 'TECHNICIAN' ? ' selected' : '') + '>Technician</option><option value="ADMIN"' + (emp.role === 'ADMIN' ? ' selected' : '') + '>Admin</option></select></div>' +
        '<div class="form-group"><label class="form-label">Department</label><select class="select" id="em-dept">' + deptOpts + '</select></div>' +
        '<div class="form-group"><label class="form-label">Designation</label><input class="input" id="em-desig" value="' + EITSOM.esc(emp.designation || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Phone</label><input class="input" id="em-phone" value="' + EITSOM.esc(emp.phone || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Office Location</label><input class="input" id="em-loc" value="' + EITSOM.esc(emp.officeLocation || '') + '" /></div>' +
        '<div class="form-group"><label class="form-label">Hire Date</label><input class="input" type="date" id="em-hire" value="' + EITSOM.esc((emp.hireDate || '').slice(0, 10)) + '" /></div>' +
        '<div class="form-group"><label class="form-label">Employment Status</label><select class="select" id="em-status"><option value="ACTIVE"' + (emp.employmentStatus === 'ACTIVE' ? ' selected' : '') + '>Active</option><option value="ON_LEAVE"' + (emp.employmentStatus === 'ON_LEAVE' ? ' selected' : '') + '>On Leave</option><option value="TERMINATED"' + (emp.employmentStatus === 'TERMINATED' ? ' selected' : '') + '>Terminated</option></select></div>' +
      '</div></form>';

    EITSOM.showModal({
      title: isNew ? 'Add New Employee' : 'Edit ' + emp.employeeCode,
      size: 'lg',
      body: body,
      footer: '<button type="button" class="btn btn-secondary" data-modal-close>Cancel</button><button type="button" class="btn btn-primary" id="btn-save-emp">Save Employee</button>',
    });

    document.getElementById('btn-save-emp').addEventListener('click', async function () {
      var formEl = document.getElementById('emp-form');
      EITSOMValidate.clearFormErrors(formEl);
      var nameEl = document.getElementById('em-name');
      var emailEl = document.getElementById('em-email');
      var pwdEl = document.getElementById('em-pwd');
      var email = EITSOMValidate.sanitizeEmail(emailEl.value);
      emailEl.value = email;
      var bad = false;
      if (EITSOMValidate.cleanText(nameEl.value).length < 2) { EITSOMValidate.setFieldError(nameEl, 'Full name is required.'); bad = true; }
      if (!EITSOMValidate.isValidEmail(email)) { EITSOMValidate.setFieldError(emailEl, 'Please enter a valid email address (e.g., name@example.com).'); bad = true; }
      if (isNew && (!pwdEl.value || pwdEl.value.length < 8)) { EITSOMValidate.setFieldError(pwdEl, 'Password must be at least 8 characters.'); bad = true; }
      if (bad) return;

      var deptVal = document.getElementById('em-dept').value;
      var payload = {
        employeeCode: document.getElementById('em-code').value.trim(),
        fullName: EITSOMValidate.cleanText(nameEl.value),
        email: email,
        role: document.getElementById('em-role').value,
        departmentId: deptVal ? Number(deptVal) : null,
        designation: document.getElementById('em-desig').value.trim(),
        phone: document.getElementById('em-phone').value.trim(),
        officeLocation: document.getElementById('em-loc').value.trim(),
        hireDate: document.getElementById('em-hire').value,
        employmentStatus: document.getElementById('em-status').value,
      };
      if (isNew) payload.password = pwdEl.value;
      try {
        if (isNew) { await EITSOM.api.post('/employees', payload); EITSOM.toast('Employee added', 'success'); }
        else { await EITSOM.api.put('/employees/' + emp.id, payload); EITSOM.toast('Employee updated', 'success'); }
        EITSOM.closeModal();
        load();
      } catch (err) { EITSOM.toast(err.message, 'error'); }
    });
  }

  document.getElementById('emp-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-dept').addEventListener('change', load);
  document.getElementById('filter-status').addEventListener('change', load);
  document.getElementById('btn-new-emp').addEventListener('click', function () { openForm(null); });
  load();
})();
