(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'profile',
    title: 'My Profile & Security',
    subtitle: 'Manage personal details and update your password',
  });
  if (!ctx) return;

  async function load() {
    try {
      var res = await EITSOM.api.get('/profile');
      var p = res.data || {};
      document.getElementById('profile-hero').innerHTML =
        '<div class="avatar lg">' + EITSOM.esc(EITSOM.getInitials(p.fullName)) + '</div>' +
        '<div><h3 style="margin:0 0 4px;font-size:18px;">' + EITSOM.esc(p.fullName) + '</h3>' +
        '<div style="color:var(--text-secondary);font-size:13.5px;margin-bottom:6px;">' + EITSOM.esc(p.email) + '</div>' +
        '<div style="display:flex;gap:6px;flex-wrap:wrap;">' + EITSOM.badge(p.role) + (p.employeeCode ? ' <span class="badge gray mono">' + EITSOM.esc(p.employeeCode) + '</span>' : '') + '</div></div>';

      document.getElementById('prof-fullName').value = p.fullName || '';
      document.getElementById('prof-phone').value = p.phone || '';
      document.getElementById('prof-jobTitle').value = p.jobTitle || '';
      document.getElementById('prof-location').value = p.officeLocation || '';

      document.getElementById('profile-summary').innerHTML =
        '<div><strong>Department:</strong> ' + EITSOM.esc(p.departmentName || '—') + '</div>' +
        '<div><strong>Employment Status:</strong> ' + EITSOM.badge(p.employmentStatus || 'ACTIVE') + '</div>' +
        '<div><strong>Hire Date:</strong> ' + EITSOM.formatDate(p.hireDate) + '</div>' +
        '<div><strong>Assigned Assets:</strong> ' + (p.assignedAssetCount || 0) + '</div>' +
        '<div><strong>Tickets Submitted:</strong> ' + (p.ticketCount || 0) + '</div>';
    } catch (err) {
      EITSOM.toast(err.message, 'error');
    }
  }

  document.getElementById('profile-form').addEventListener('submit', async function (e) {
    e.preventDefault();
    EITSOMValidate.clearFormErrors(this);
    var nameEl = document.getElementById('prof-fullName');
    var name = EITSOMValidate.cleanText(nameEl.value);
    if (name.length < 2) { EITSOMValidate.setFieldError(nameEl, 'Full name is required.'); return; }
    try {
      await EITSOM.api.put('/profile', {
        fullName: name,
        phone: document.getElementById('prof-phone').value.trim(),
        jobTitle: document.getElementById('prof-jobTitle').value.trim(),
        officeLocation: document.getElementById('prof-location').value.trim(),
      });
      EITSOM.toast('Profile updated successfully', 'success');
      load();
    } catch (err) { EITSOM.toast(err.message, 'error'); }
  });

  document.getElementById('password-form').addEventListener('submit', async function (e) {
    e.preventDefault();
    EITSOMValidate.clearFormErrors(this);
    var curEl = document.getElementById('pwd-current');
    var newEl = document.getElementById('pwd-new');
    var conEl = document.getElementById('pwd-confirm');
    if (!curEl.value) { EITSOMValidate.setFieldError(curEl, 'Current password is required.'); return; }
    if (newEl.value.length < 8) { EITSOMValidate.setFieldError(newEl, 'New password must be at least 8 characters.'); return; }
    if (newEl.value !== conEl.value) { EITSOMValidate.setFieldError(conEl, 'Passwords do not match.'); return; }
    try {
      var res = await EITSOM.api.post('/profile/password', { currentPassword: curEl.value, newPassword: newEl.value });
      curEl.value = ''; newEl.value = ''; conEl.value = '';
      EITSOM.toast(res.message || 'Password updated', 'success');
    } catch (err) { EITSOM.toast(err.message, 'error'); }
  });

  load();
})();
