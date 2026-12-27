(async function () {
  var ctx = await EITSOMLayout.initPage({
    activeKey: 'admin',
    title: 'Admin Panel',
    subtitle: 'Unified enterprise control center for EITSOM administration',
    requireAdmin: true,
  });
  if (!ctx) return;

  var s = {};
  try {
    var res = await EITSOM.api.get('/dashboard');
    s = res.data || {};
  } catch (e) {}
  var k = s.kpis || {};

  var modules = [
    { href: 'dashboard.html', title: 'Dashboard Overview', desc: 'Live KPIs, SLA health, ticket trends & recent activity.', stat: (k.openTickets || 0) + ' open', tone: 'blue' },
    { href: 'employees.html', title: 'Employee Management', desc: 'Add, edit, search, and assign employees to departments.', stat: (s.totalEmployees || 0) + ' employees', tone: 'blue' },
    { href: 'technicians.html', title: 'Technician Management', desc: 'Manage support engineers, skills, availability & workload.', stat: (s.totalTechnicians || 0) + ' technicians', tone: 'sky' },
    { href: 'users.html', title: 'User Management', desc: 'Control login accounts, roles, password resets & access status.', stat: (s.totalUsers || s.activeUsers || 0) + ' accounts', tone: 'purple' },
    { href: 'departments.html', title: 'Department Management', desc: 'Organize departments, leads, headcount & assets.', stat: (s.totalDepartments != null ? s.totalDepartments + ' depts' : 'Org structure'), tone: 'purple' },
    { href: 'assets.html', title: 'Asset Management', desc: 'Laptops, desktops, monitors, keyboards, mice & printers.', stat: (s.totalAssets || 0) + ' assets', tone: 'green' },
    { href: 'tickets.html', title: 'Ticket Management', desc: 'Triage incidents, assign technicians & monitor SLAs.', stat: (k.totalTickets || 0) + ' tickets', tone: 'amber' },
    { href: 'changes.html', title: 'Change Request Management', desc: 'Review and approve maintenance windows & RFCs.', stat: (s.pendingChanges || 0) + ' pending', tone: 'red' },
    { href: 'kb.html', title: 'Knowledge Base Management', desc: 'Author and publish enterprise SOPs & troubleshooting guides.', stat: (s.publishedArticles || 0) + ' published', tone: 'blue' },
    { href: 'reports.html', title: 'Reports & Analytics', desc: 'Department, asset, SLA & technician performance CSV exports.', stat: (k.slaCompliance == null ? 100 : k.slaCompliance) + '% SLA met', tone: 'green' },
    { href: 'audit.html', title: 'Audit Logs', desc: 'Inspect immutable login, ticket, asset & RBAC trails.', stat: 'Compliance log', tone: 'purple' },
    { href: 'settings.html', title: 'System Settings', desc: 'Configure organization defaults, SLA, notifications & security.', stat: 'Configuration', tone: 'sky' },
  ];

  document.getElementById('admin-grid').innerHTML = modules.map(function (m) {
    return '<a class="admin-module-card" href="' + m.href + '">' +
      '<div style="display:flex;justify-content:space-between;align-items:center;width:100%;">' +
        '<div class="kpi-icon ' + m.tone + '" style="font-weight:800;">' + m.title.charAt(0) + '</div>' +
        '<span class="badge gray">' + EITSOM.esc(m.stat) + '</span>' +
      '</div>' +
      '<div style="font-weight:700;font-size:15.5px;color:var(--text);">' + EITSOM.esc(m.title) + '</div>' +
      '<div style="font-size:13px;color:var(--text-secondary);line-height:1.45;">' + EITSOM.esc(m.desc) + '</div>' +
    '</a>';
  }).join('');
})();
