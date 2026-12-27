(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'dashboard',
    title: 'Service Desk Dashboard',
    subtitle: 'Real-time ITSM operations, SLA compliance & insights',
  });
  if (!ctx) return;

  async function load() {
    try {
      var res = await EITSOM.api.get('/dashboard');
      var data = res.data || {};
      var k = data.kpis || {};

      var kpiHtml =
        '<div class="kpi-card"><div><div class="kpi-label">Total Tickets</div><div class="kpi-value">' + (k.totalTickets || 0) + '</div><div class="kpi-hint">' + (k.resolvedTickets || 0) + ' resolved / closed</div></div><div class="kpi-icon blue"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/></svg></div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Active Queue</div><div class="kpi-value">' + ((k.openTickets || 0) + (k.inProgressTickets || 0) + (k.pendingTickets || 0)) + '</div><div class="kpi-hint">' + (k.openTickets || 0) + ' open &bull; ' + (k.inProgressTickets || 0) + ' in progress</div></div><div class="kpi-icon amber"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg></div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">SLA Breached</div><div class="kpi-value">' + (k.slaBreached || 0) + '</div><div class="kpi-hint">' + (k.criticalOpen || 0) + ' critical open</div></div><div class="kpi-icon red"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z"/><path d="M12 9v4M12 17h.01"/></svg></div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">' + (ctx.isStaff ? 'Assets Tracked' : 'My Assets') + '</div><div class="kpi-value">' + (data.totalAssets || 0) + '</div><div class="kpi-hint">' + (ctx.isStaff ? (data.totalEmployees || 0) + ' employees &bull; ' + (data.totalTechnicians || 0) + ' techs' : (data.publishedArticles || 0) + ' KB guides') + '</div></div><div class="kpi-icon purple"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h8M12 17v4"/></svg></div></div>';
      document.getElementById('dashboard-kpis').innerHTML = kpiHtml;

      EITSOM.renderBars('chart-status', data.byStatus || [], 'No tickets yet.');
      EITSOM.renderBars('chart-priority', data.byPriority || [], 'No tickets yet.');
      EITSOM.renderBars('chart-category', data.byCategory || [], 'No tickets yet.');
      EITSOM.renderBars('chart-trend', data.recentTrend || [], 'No tickets created in the last 7 days.');

      document.getElementById('mttr-badge').textContent = 'Avg ' + (k.avgResolutionHours || 0) + 'h MTTR';
      document.getElementById('sla-summary').innerHTML =
        EITSOM.renderSlaRing(k.slaCompliance == null ? 100 : k.slaCompliance) +
        '<div style="display:grid;gap:8px;font-size:13px;">' +
          '<div><strong>' + (data.publishedArticles || 0) + '</strong> Published KB Articles</div>' +
          (ctx.isStaff ? '<div><strong>' + (data.pendingChanges || 0) + '</strong> Pending RFCs</div><div><strong>' + (data.activeUsers || 0) + '</strong> Active Users</div>' : '') +
          '<div><strong>' + (k.slaBreached || 0) + '</strong> Past SLA Target</div>' +
        '</div>';

      var recent = data.recentTickets || [];
      var wrap = document.getElementById('recent-tickets-wrap');
      if (!recent.length) {
        wrap.innerHTML = '<div class="empty-state"><h3>No tickets yet</h3><p>Create your first IT incident or service request to start tracking.</p></div>';
        return;
      }
      wrap.innerHTML =
        '<table class="table"><thead><tr><th>Ticket</th><th>Title</th><th>Category</th><th>Priority</th><th>Status</th><th>Assignee</th><th>Created</th></tr></thead><tbody>' +
        recent.map(function (t) {
          return '<tr class="clickable" data-ticket-id="' + t.id + '">' +
            '<td class="mono" style="font-weight:600;color:var(--primary);">' + EITSOM.esc(t.ticketNumber) + '</td>' +
            '<td><div class="cell-title">' + EITSOM.esc(t.title) + '</div><div class="cell-sub">by ' + EITSOM.esc(t.requesterName) + '</div></td>' +
            '<td>' + EITSOM.esc(EITSOM.humanize(t.category)) + '</td>' +
            '<td>' + EITSOM.badge(t.priority) + '</td>' +
            '<td>' + EITSOM.badge(t.status) + '</td>' +
            '<td>' + (t.assigneeName ? EITSOM.esc(t.assigneeName) : '<span style="color:var(--text-muted);">Unassigned</span>') + '</td>' +
            '<td style="white-space:nowrap;font-size:12.5px;color:var(--text-secondary);">' + EITSOM.formatDateTime(t.createdAt) + '</td>' +
          '</tr>';
        }).join('') + '</tbody></table>';

      wrap.querySelectorAll('tr[data-ticket-id]').forEach(function (tr) {
        tr.addEventListener('click', function () {
          window.location.href = 'tickets.html?id=' + tr.getAttribute('data-ticket-id');
        });
      });
    } catch (err) {
      EITSOM.toast(err.message, 'error');
      document.getElementById('recent-tickets-wrap').innerHTML =
        '<div class="empty-state"><h3>Unable to load dashboard</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
    }
  }

  document.getElementById('btn-refresh').addEventListener('click', load);
  load();
})();
