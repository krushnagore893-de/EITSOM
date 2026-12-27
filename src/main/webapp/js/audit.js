(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'audit',
    title: 'Security Audit Logs',
    subtitle: 'Immutable compliance log of all authentication and ITSM events',
    requireAdmin: true,
  });
  if (!ctx) return;

  async function load() {
    var wrap = document.getElementById('audit-table-wrap');
    try {
      var res = await EITSOM.api.get('/audit-logs', {
        search: document.getElementById('filter-search').value.trim(),
        entityType: document.getElementById('filter-entity').value,
        limit: 150,
      });
      var logs = res.data || [];
      if (!logs.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No audit events recorded</h3></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>Timestamp</th><th>Actor</th><th>Action</th><th>Module</th><th>Entity</th><th>Details</th><th>IP</th></tr></thead><tbody>' +
        logs.map(function (l) {
          var tone = /FAILED|DELETED|REJECTED/.test(l.action) ? 'red' : /APPROVED|SUCCESS/.test(l.action) ? 'green' : 'blue';
          return '<tr><td style="white-space:nowrap;font-size:12.5px;">' + EITSOM.formatDateTime(l.createdAt) + '</td>' +
            '<td><div class="cell-title" style="font-size:13px;">' + EITSOM.esc(l.userName || 'System') + '</div><div class="cell-sub">' + EITSOM.esc(l.userEmail || '—') + '</div></td>' +
            '<td><span class="badge mono ' + tone + '">' + EITSOM.esc(l.action) + '</span></td>' +
            '<td style="font-size:12.5px;font-weight:600;">' + EITSOM.esc(l.entityType) + '</td>' +
            '<td class="mono">' + EITSOM.esc(l.entityId || '—') + '</td>' +
            '<td style="font-size:13px;color:var(--text-secondary);max-width:300px;">' + EITSOM.esc(l.details) + '</td>' +
            '<td class="mono" style="font-size:12px;color:var(--text-muted);">' + EITSOM.esc(l.ipAddress || '—') + '</td></tr>';
        }).join('') + '</tbody></table>';
    } catch (err) {
      wrap.innerHTML = '<div class="empty-state"><h3>Unable to load audit logs</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
      EITSOM.toast(err.message, 'error');
    }
  }

  document.getElementById('audit-filter-form').addEventListener('submit', function (e) { e.preventDefault(); load(); });
  document.getElementById('filter-entity').addEventListener('change', load);
  document.getElementById('btn-refresh').addEventListener('click', load);
  load();
})();
