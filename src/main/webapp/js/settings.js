(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'settings',
    title: 'System Settings',
    subtitle: 'Configure organization defaults, SLA policies, notifications & security',
    requireAdmin: true,
  });
  if (!ctx) return;

  var ITEMS = [];
  var activeCategory = 'ALL';
  var persisted = true;

  var CATEGORY_META = {
    GENERAL: { title: 'General Organization Settings', desc: 'Branding, contact details, and regional defaults.' },
    SLA: { title: 'SLA & Ticket Defaults', desc: 'Ticket routing, default priority, and technician workload caps.' },
    NOTIFICATIONS: { title: 'Notification Preferences', desc: 'Control in-app alerts and ticket lifecycle notifications.' },
    SECURITY: { title: 'Security & Access Policy', desc: 'Session timeout, password policy, and registration controls.' },
  };

  var TIMEZONES = ['Asia/Kolkata', 'UTC', 'America/New_York', 'America/Los_Angeles', 'Europe/London', 'Europe/Berlin', 'Asia/Singapore', 'Australia/Sydney'];
  var PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];

  async function load() {
    var wrap = document.getElementById('settings-wrap');
    wrap.innerHTML = '<div class="spinner-center"><div class="spinner"></div> Loading system settings...</div>';
    try {
      var res = await EITSOM.api.get('/settings');
      var data = res.data || {};
      ITEMS = data.items || [];
      persisted = data.persisted !== false;

      var banner = document.getElementById('settings-banner');
      if (!persisted) {
        banner.innerHTML = '<strong>Database Migration Pending:</strong> Showing default settings. Run <span class="mono">database/upgrade_admin_settings.sql</span> in MySQL Workbench to enable saving changes.';
        banner.classList.remove('hidden');
      } else {
        banner.classList.add('hidden');
      }

      render();
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load system settings</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
    }
  }

  function renderField(item) {
    var id = 'set-' + item.settingKey.replace(/[^a-zA-Z0-9_-]/g, '-');
    var inputHtml = '';
    if (item.valueType === 'BOOLEAN') {
      var checked = String(item.settingValue).toLowerCase() === 'true';
      inputHtml = '<label style="display:inline-flex;align-items:center;gap:8px;font-weight:600;cursor:pointer;margin-top:6px;">' +
        '<input type="checkbox" data-key="' + EITSOM.esc(item.settingKey) + '" data-type="BOOLEAN" id="' + id + '"' + (checked ? ' checked' : '') + ' /> ' +
        (checked ? 'Enabled' : 'Disabled') + '</label>';
    } else if (item.valueType === 'SELECT') {
      var opts = item.settingKey === 'org.timezone' ? TIMEZONES : PRIORITIES;
      inputHtml = '<select class="select" data-key="' + EITSOM.esc(item.settingKey) + '" data-type="SELECT" id="' + id + '">' +
        opts.map(function (o) {
          return '<option value="' + o + '"' + (item.settingValue === o ? ' selected' : '') + '>' + o + '</option>';
        }).join('') + '</select>';
    } else if (item.valueType === 'NUMBER') {
      inputHtml = '<input class="input" type="number" data-key="' + EITSOM.esc(item.settingKey) + '" data-type="NUMBER" id="' + id + '" value="' + EITSOM.esc(item.settingValue) + '" />';
    } else if (item.valueType === 'EMAIL') {
      inputHtml = '<input class="input" type="email" data-key="' + EITSOM.esc(item.settingKey) + '" data-type="EMAIL" id="' + id + '" value="' + EITSOM.esc(item.settingValue) + '" />';
    } else {
      inputHtml = '<input class="input" type="text" data-key="' + EITSOM.esc(item.settingKey) + '" data-type="TEXT" id="' + id + '" value="' + EITSOM.esc(item.settingValue) + '" />';
    }

    var meta = item.updatedAt
      ? '<div style="font-size:11px;color:var(--text-muted);margin-top:4px;">Last updated ' + EITSOM.formatDateTime(item.updatedAt) + (item.updatedByName ? ' by ' + EITSOM.esc(item.updatedByName) : '') + '</div>'
      : '';

    return '<div class="form-group">' +
      '<label class="form-label" for="' + id + '">' + EITSOM.esc(item.label) + '</label>' +
      inputHtml +
      (item.description ? '<div style="font-size:12px;color:var(--text-secondary);margin-top:3px;">' + EITSOM.esc(item.description) + '</div>' : '') +
      meta +
    '</div>';
  }

  function render() {
    var wrap = document.getElementById('settings-wrap');
    var groups = ['GENERAL', 'SLA', 'NOTIFICATIONS', 'SECURITY'].filter(function (c) {
      return activeCategory === 'ALL' || activeCategory === c;
    });

    wrap.innerHTML = groups.map(function (cat) {
      var list = ITEMS.filter(function (i) { return i.category === cat; });
      if (!list.length) return '';
      var meta = CATEGORY_META[cat] || { title: cat, desc: '' };
      return '<div class="card" style="margin-bottom:20px;">' +
        '<div class="card-header"><div><h3 class="card-title">' + EITSOM.esc(meta.title) + '</h3>' +
        '<div style="font-size:12.5px;color:var(--text-secondary);margin-top:2px;">' + EITSOM.esc(meta.desc) + '</div></div></div>' +
        '<div style="padding:20px;"><div class="form-grid">' + list.map(renderField).join('') + '</div></div>' +
      '</div>';
    }).join('');

    wrap.querySelectorAll('input[type="checkbox"][data-type="BOOLEAN"]').forEach(function (cb) {
      cb.addEventListener('change', function () {
        if (cb.parentNode && cb.parentNode.lastChild) {
          cb.parentNode.lastChild.textContent = ' ' + (cb.checked ? 'Enabled' : 'Disabled');
        }
      });
    });
  }

  async function save() {
    var btn = document.getElementById('btn-save-settings');
    var updates = {};
    document.querySelectorAll('#settings-wrap [data-key]').forEach(function (el) {
      var key = el.getAttribute('data-key');
      var type = el.getAttribute('data-type');
      updates[key] = type === 'BOOLEAN' ? (el.checked ? 'true' : 'false') : el.value.trim();
    });

    if (!Object.keys(updates).length) {
      EITSOM.toast('No settings to save', 'info');
      return;
    }

    btn.disabled = true;
    btn.textContent = 'Saving...';
    try {
      var res = await EITSOM.api.put('/settings', { settings: updates });
      ITEMS = (res.data && res.data.items) || ITEMS;
      persisted = true;
      document.getElementById('settings-banner').classList.add('hidden');
      EITSOM.toast('System settings saved', 'success');
      render();
    } catch (err) {
      EITSOM.toast(err.message, 'error');
    } finally {
      btn.disabled = false;
      btn.textContent = 'Save Settings';
    }
  }

  document.querySelectorAll('#settings-tabs [data-cat]').forEach(function (tab) {
    tab.addEventListener('click', function () {
      activeCategory = tab.getAttribute('data-cat');
      document.querySelectorAll('#settings-tabs [data-cat]').forEach(function (t) {
        t.className = t === tab ? 'btn btn-primary btn-sm' : 'btn btn-secondary btn-sm';
      });
      render();
    });
  });

  document.getElementById('btn-save-settings').addEventListener('click', save);
  document.getElementById('btn-reload-settings').addEventListener('click', load);
  load();
})();
