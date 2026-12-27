(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'reports',
    title: 'Reports & Analytics',
    subtitle: 'Department, asset inventory, SLA & technician performance reports',
    requireStaff: true,
  });
  if (!ctx) return;

  var REPORT = null;

  async function load() {
    try {
      var res = await EITSOM.api.get('/reports');
      REPORT = res.data || {};
      var ts = REPORT.ticketSummary || {};
      var as = REPORT.assetSummary || {};
      var depts = REPORT.departmentReports || [];
      var techs = REPORT.technicianPerformance || [];
      var exp = REPORT.expiringWarranties || [];

      document.getElementById('report-kpis').innerHTML =
        '<div class="kpi-card"><div><div class="kpi-label">Total Tickets</div><div class="kpi-value">' + (ts.total || 0) + '</div><div class="kpi-hint">' + (ts.unassigned || 0) + ' unassigned</div></div><div class="kpi-icon blue">T</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Pending / Active</div><div class="kpi-value">' + ((ts.open || 0) + (ts.inProgress || 0) + (ts.pending || 0)) + '</div><div class="kpi-hint">' + (ts.open || 0) + ' open &bull; ' + (ts.inProgress || 0) + ' active</div></div><div class="kpi-icon amber">P</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Resolved &amp; Closed</div><div class="kpi-value">' + ((ts.resolved || 0) + (ts.closed || 0)) + '</div><div class="kpi-hint">Avg MTTR: ' + (ts.avgResolutionHours || 0) + 'h</div></div><div class="kpi-icon green">R</div></div>' +
        '<div class="kpi-card"><div><div class="kpi-label">Total Asset Value</div><div class="kpi-value" style="font-size:22px;">' + EITSOM.formatCurrency(as.totalValue) + '</div><div class="kpi-hint">' + (as.total || 0) + ' assets (' + (as.assigned || 0) + ' assigned)</div></div><div class="kpi-icon purple">$</div></div>';

      EITSOM.renderBars('chart-assets-type', REPORT.assetsByType || [], 'No assets recorded.');
      document.getElementById('report-sla-summary').innerHTML =
        EITSOM.renderSlaRing(ts.slaCompliance == null ? 100 : ts.slaCompliance) +
        '<div style="display:grid;gap:8px;font-size:13px;">' +
          '<div><strong>' + (as.inStock || 0) + '</strong> In Stock</div>' +
          '<div><strong>' + (as.maintenance || 0) + '</strong> In Maintenance</div>' +
          '<div><strong>' + (as.retired || 0) + '</strong> Retired</div>' +
          '<div><strong>' + (ts.slaBreached || 0) + '</strong> SLA Breached</div>' +
        '</div>';

      document.getElementById('dept-report-wrap').innerHTML =
        '<table class="table"><thead><tr><th>Code</th><th>Department</th><th>Employees</th><th>Assets</th><th>Total Tickets</th><th>Pending</th><th>Resolved</th><th>SLA Met</th></tr></thead><tbody>' +
        depts.map(function (d) {
          var tone = d.slaCompliance >= 90 ? 'green' : d.slaCompliance >= 75 ? 'amber' : 'red';
          return '<tr><td class="mono" style="font-weight:600;">' + EITSOM.esc(d.code) + '</td><td style="font-weight:600;">' + EITSOM.esc(d.name) + '</td><td>' + d.employees + '</td><td>' + d.assets + '</td><td>' + d.totalTickets + '</td><td>' + d.pendingTickets + '</td><td>' + d.resolvedTickets + '</td><td><span class="badge ' + tone + '">' + d.slaCompliance + '%</span></td></tr>';
        }).join('') + '</tbody></table>';

      document.getElementById('tech-report-wrap').innerHTML =
        '<table class="table"><thead><tr><th>Technician</th><th>Specialization</th><th>Availability</th><th>Active</th><th>Resolved</th><th>Avg MTTR</th><th>SLA %</th></tr></thead><tbody>' +
        techs.map(function (t) {
          var tone = t.slaCompliance >= 90 ? 'green' : t.slaCompliance >= 75 ? 'amber' : 'red';
          return '<tr><td><div class="cell-title">' + EITSOM.esc(t.fullName) + '</div><div class="cell-sub">' + EITSOM.esc(t.email) + '</div></td><td>' + EITSOM.esc(EITSOM.humanize(t.specialization)) + '</td><td>' + EITSOM.badge(t.availability) + '</td><td>' + t.activeTickets + '/' + t.maxActiveTickets + '</td><td><strong>' + t.resolvedTickets + '</strong></td><td>' + (t.avgResolutionHours || 0) + 'h</td><td><span class="badge ' + tone + '">' + t.slaCompliance + '%</span></td></tr>';
        }).join('') + '</tbody></table>';

      var wCard = document.getElementById('warranty-card');
      if (exp.length) {
        wCard.classList.remove('hidden');
        document.getElementById('warranty-report-wrap').innerHTML =
          '<table class="table"><thead><tr><th>Tag</th><th>Asset</th><th>Type</th><th>Assigned To</th><th>Expiry</th></tr></thead><tbody>' +
          exp.map(function (a) {
            return '<tr><td class="mono">' + EITSOM.esc(a.assetTag) + '</td><td style="font-weight:600;">' + EITSOM.esc(a.name) + '</td><td>' + EITSOM.esc(EITSOM.humanize(a.assetType)) + '</td><td>' + EITSOM.esc(a.assignedToName || 'Unassigned') + '</td><td><span class="badge amber">' + EITSOM.formatDate(a.warrantyExpiry) + '</span></td></tr>';
          }).join('') + '</tbody></table>';
      } else {
        wCard.classList.add('hidden');
      }
    } catch (err) {
      EITSOM.toast(err.message, 'error');
      document.getElementById('dept-report-wrap').innerHTML = '<div class="empty-state"><h3>Unable to generate report</h3><p>' + EITSOM.esc(err.message) + '</p></div>';
    }
  }

  document.getElementById('btn-csv-dept').addEventListener('click', function () {
    if (!REPORT) return;
    EITSOM.exportCsv('eitsom-department-report.csv',
      ['Code', 'Department', 'Employees', 'Assets', 'Total Tickets', 'Pending', 'Resolved', 'SLA %'],
      (REPORT.departmentReports || []).map(function (d) { return [d.code, d.name, d.employees, d.assets, d.totalTickets, d.pendingTickets, d.resolvedTickets, d.slaCompliance]; }));
  });
  document.getElementById('btn-csv-tech').addEventListener('click', function () {
    if (!REPORT) return;
    EITSOM.exportCsv('eitsom-technician-performance.csv',
      ['Technician', 'Email', 'Specialization', 'Active', 'Resolved', 'Avg Hours', 'SLA %'],
      (REPORT.technicianPerformance || []).map(function (t) { return [t.fullName, t.email, t.specialization, t.activeTickets, t.resolvedTickets, t.avgResolutionHours, t.slaCompliance]; }));
  });
  document.getElementById('btn-refresh').addEventListener('click', load);
  load();
})();
