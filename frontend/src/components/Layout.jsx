import React, { useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { getInitials, humanize } from '../utils/format';
import { Icons } from './Icons';

const PAGE_META = {
  dashboard: { title: 'Service Desk Dashboard', subtitle: 'Real-time ITSM operations, SLA compliance & insights' },
  tickets: { title: 'Incidents & Service Requests', subtitle: 'Track, triage, assign, and resolve IT tickets with SLA targets' },
  assets: { title: 'IT Asset Management (CMDB)', subtitle: 'Laptops, desktops, monitors, keyboards, mice, printers & licenses' },
  changes: { title: 'Change Management (CAB)', subtitle: 'Risk-assessed Requests for Change & maintenance windows' },
  kb: { title: 'Knowledge Base', subtitle: 'Self-service IT guides, SOPs, and troubleshooting playbooks' },
  employees: { title: 'Employee Management', subtitle: 'Manage employee records, roles, designations & departments' },
  technicians: { title: 'Technician Management', subtitle: 'Support engineer roster, specializations & active ticket workload' },
  departments: { title: 'Department Management', subtitle: 'Organizational units, leads, headcount & asset ownership' },
  reports: { title: 'Reports & Analytics', subtitle: 'Department, asset inventory, SLA & technician performance reports' },
  notifications: { title: 'Notifications', subtitle: 'Ticket creations, assignments, status updates & resolution alerts' },
  profile: { title: 'My Profile & Security', subtitle: 'Manage personal details and update your password' },
  admin: { title: 'Admin Panel', subtitle: 'Unified enterprise control center for EITSOM administration' },
  users: { title: 'Users & Access Control', subtitle: 'Role-based accounts and directory management' },
  audit: { title: 'Security Audit Logs', subtitle: 'Immutable compliance log of all authentication and ITSM events' },
};

export function Layout({ activePage, onNavigate, unreadCount = 0, children }) {
  const { user, logout, dbStatus, isAdmin, isTechnician, isStaff } = useAuth();
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const meta = PAGE_META[activePage] || PAGE_META.dashboard;

  const navTo = (key) => {
    onNavigate(key);
    setSidebarOpen(false);
  };

  return (
    <div className="app-shell">
      <aside className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="sidebar-brand">
          <div className="brand-mark">EI</div>
          <div className="brand-text">
            <h1>EITSOM</h1>
            <span>Enterprise ITSM Suite</span>
          </div>
        </div>

        <nav className="sidebar-nav">
          <div className="nav-section-label">Workspace</div>
          <button
            type="button"
            className={`nav-item ${activePage === 'dashboard' ? 'active' : ''}`}
            onClick={() => navTo('dashboard')}
          >
            <Icons.Dashboard /> Dashboard
          </button>
          <button
            type="button"
            className={`nav-item ${activePage === 'tickets' ? 'active' : ''}`}
            onClick={() => navTo('tickets')}
          >
            <Icons.Ticket /> {isAdmin ? 'All Tickets' : isTechnician ? 'Assigned Tickets' : 'My Tickets'}
          </button>
          <button
            type="button"
            className={`nav-item ${activePage === 'assets' ? 'active' : ''}`}
            onClick={() => navTo('assets')}
          >
            <Icons.Asset /> {isStaff ? 'Asset Management' : 'My Assets'}
          </button>
          <button
            type="button"
            className={`nav-item ${activePage === 'kb' ? 'active' : ''}`}
            onClick={() => navTo('kb')}
          >
            <Icons.Book /> Knowledge Base
          </button>
          <button
            type="button"
            className={`nav-item ${activePage === 'notifications' ? 'active' : ''}`}
            onClick={() => navTo('notifications')}
          >
            <Icons.Bell /> Notifications
            {unreadCount > 0 && <span className="sidebar-nav-badge">{unreadCount}</span>}
          </button>

          {isStaff && (
            <>
              <div className="nav-section-label">IT Operations</div>
              <button
                type="button"
                className={`nav-item ${activePage === 'employees' ? 'active' : ''}`}
                onClick={() => navTo('employees')}
              >
                <Icons.Users /> Employees
              </button>
              <button
                type="button"
                className={`nav-item ${activePage === 'technicians' ? 'active' : ''}`}
                onClick={() => navTo('technicians')}
              >
                <Icons.Wrench /> Technicians
              </button>
              <button
                type="button"
                className={`nav-item ${activePage === 'departments' ? 'active' : ''}`}
                onClick={() => navTo('departments')}
              >
                <Icons.Building /> Departments
              </button>
              <button
                type="button"
                className={`nav-item ${activePage === 'reports' ? 'active' : ''}`}
                onClick={() => navTo('reports')}
              >
                <Icons.BarChart /> Reports &amp; Analytics
              </button>
              <button
                type="button"
                className={`nav-item ${activePage === 'changes' ? 'active' : ''}`}
                onClick={() => navTo('changes')}
              >
                <Icons.Change /> Change Requests
              </button>
            </>
          )}

          {isAdmin && (
            <>
              <div className="nav-section-label">Administration</div>
              <button
                type="button"
                className={`nav-item ${activePage === 'admin' ? 'active' : ''}`}
                onClick={() => navTo('admin')}
              >
                <Icons.Settings /> Admin Panel
              </button>
              <button
                type="button"
                className={`nav-item ${activePage === 'audit' ? 'active' : ''}`}
                onClick={() => navTo('audit')}
              >
                <Icons.Shield /> Audit Logs
              </button>
            </>
          )}

          <div className="nav-section-label">Account</div>
          <button
            type="button"
            className={`nav-item ${activePage === 'profile' ? 'active' : ''}`}
            onClick={() => navTo('profile')}
          >
            <Icons.User /> My Profile
          </button>
          <button
            type="button"
            className="nav-item"
            onClick={logout}
          >
            <Icons.Switch /> Switch Account
          </button>
        </nav>

        <div className="sidebar-footer">
          <div className="user-chip">
            <div className="avatar" style={{ cursor: 'pointer' }} onClick={() => navTo('profile')}>
              {getInitials(user?.fullName)}
            </div>
            <div className="user-chip-info" style={{ cursor: 'pointer' }} onClick={() => navTo('profile')}>
              <div className="user-chip-name">{user?.fullName}</div>
              <div className="user-chip-role">{humanize(user?.role)}</div>
            </div>
            <button
              type="button"
              className="icon-btn-dark"
              onClick={logout}
              title="Sign out / Switch Account"
              aria-label="Sign out"
            >
              <Icons.Logout />
            </button>
          </div>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button
              type="button"
              className="mobile-menu-btn"
              onClick={() => setSidebarOpen((v) => !v)}
              aria-label="Toggle menu"
            >
              <Icons.Menu />
            </button>
            <div>
              <h2 className="topbar-title">{meta.title}</h2>
              <div className="topbar-subtitle">{meta.subtitle}</div>
            </div>
          </div>

          <div className="topbar-right">
            <button
              type="button"
              className="notif-btn"
              onClick={() => navTo('notifications')}
              title="Notifications"
              aria-label="Notifications"
            >
              <Icons.Bell />
              {unreadCount > 0 && (
                <span className="notif-badge">{unreadCount > 99 ? '99+' : unreadCount}</span>
              )}
            </button>
            <span className="db-pill" title="MySQL JDBC Connection Status">
              <span className={`status-dot ${dbStatus === 'CONNECTED' ? '' : 'offline'}`} />
              {dbStatus === 'CONNECTED' ? 'MySQL Live' : 'DB Offline'}
            </span>
          </div>
        </header>

        <main className="content-body">{children}</main>
      </div>
    </div>
  );
}
