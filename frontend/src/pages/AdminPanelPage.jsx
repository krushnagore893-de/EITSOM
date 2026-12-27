import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { Icons } from '../components/Icons';

export function AdminPanelPage({ onNavigate, onToast }) {
  const [summary, setSummary] = useState(null);

  useEffect(() => {
    api.get('/dashboard')
      .then((res) => setSummary(res.data))
      .catch((err) => onToast(err.message, 'error'));
  }, []);

  const kpis = summary?.kpis || {};
  const modules = [
    {
      key: 'employees',
      title: 'Employee Management',
      desc: 'Add, edit, search, and assign employees to departments.',
      stat: `${summary?.totalEmployees ?? 0} employees`,
      icon: <Icons.Users />,
      tone: 'blue',
    },
    {
      key: 'technicians',
      title: 'Technician Management',
      desc: 'Manage IT support engineers, skills, availability & workload.',
      stat: `${summary?.totalTechnicians ?? 0} technicians`,
      icon: <Icons.Wrench />,
      tone: 'sky',
    },
    {
      key: 'departments',
      title: 'Department Management',
      desc: 'Organize departments, leads, headcount, and budgets.',
      stat: 'Org structure',
      icon: <Icons.Building />,
      tone: 'purple',
    },
    {
      key: 'assets',
      title: 'Asset Management (CMDB)',
      desc: 'Track laptops, desktops, monitors, keyboards, mice & printers.',
      stat: `${summary?.totalAssets ?? 0} assets`,
      icon: <Icons.Asset />,
      tone: 'green',
    },
    {
      key: 'tickets',
      title: 'All Tickets & SLA Desk',
      desc: 'Triage incidents, assign technicians, and monitor SLAs.',
      stat: `${kpis.totalTickets ?? 0} tickets`,
      icon: <Icons.Ticket />,
      tone: 'amber',
    },
    {
      key: 'kb',
      title: 'Knowledge Base',
      desc: 'Author and publish enterprise SOPs and troubleshooting guides.',
      stat: `${summary?.publishedArticles ?? 0} published`,
      icon: <Icons.Book />,
      tone: 'blue',
    },
    {
      key: 'reports',
      title: 'Reports & Analytics',
      desc: 'Department, asset, SLA & technician performance CSV exports.',
      stat: `${kpis.slaCompliance ?? 100}% SLA met`,
      icon: <Icons.BarChart />,
      tone: 'green',
    },
    {
      key: 'changes',
      title: 'Change Management (CAB)',
      desc: 'Review and approve high-risk maintenance windows & RFCs.',
      stat: `${summary?.pendingChanges ?? 0} pending`,
      icon: <Icons.Change />,
      tone: 'red',
    },
    {
      key: 'audit',
      title: 'Security Audit Logs',
      desc: 'Inspect immutable login, ticket, asset & RBAC event trails.',
      stat: 'Compliance log',
      icon: <Icons.Shield />,
      tone: 'purple',
    },
  ];

  return (
    <div>
      <div className="alert info" style={{ marginBottom: 20 }}>
        <strong>Administrator Control Center:</strong> Central hub to manage Employees, Technicians,
        Departments, Assets, All Tickets, Knowledge Base, Reports, and Security Audit Logs.
      </div>

      <div className="grid-3">
        {modules.map((m) => (
          <button
            key={m.key}
            type="button"
            className="admin-module-card"
            onClick={() => onNavigate(m.key)}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', width: '100%' }}>
              <div className={`kpi-icon ${m.tone}`}>{m.icon}</div>
              <span className="badge gray">{m.stat}</span>
            </div>
            <div style={{ fontWeight: 700, fontSize: 15.5, color: 'var(--text)' }}>{m.title}</div>
            <div style={{ fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }}>{m.desc}</div>
          </button>
        ))}
      </div>
    </div>
  );
}
