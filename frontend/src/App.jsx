import React, { useCallback, useEffect, useState } from 'react';
import { api } from './api/client';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Layout } from './components/Layout';
import { ToastStack } from './components/Toast';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { TicketsPage } from './pages/TicketsPage';
import { AssetsPage } from './pages/AssetsPage';
import { ChangesPage } from './pages/ChangesPage';
import { KnowledgeBasePage } from './pages/KnowledgeBasePage';
import { EmployeesPage } from './pages/EmployeesPage';
import { TechniciansPage } from './pages/TechniciansPage';
import { DepartmentsPage } from './pages/DepartmentsPage';
import { ReportsPage } from './pages/ReportsPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { ProfilePage } from './pages/ProfilePage';
import { AdminPanelPage } from './pages/AdminPanelPage';
import { UsersPage } from './pages/UsersPage';
import { AuditLogsPage } from './pages/AuditLogsPage';

function AppShell() {
  const { user, loading, isAdmin, isStaff } = useAuth();
  const [activePage, setActivePage] = useState('dashboard');
  const [ticketIntent, setTicketIntent] = useState({ create: false, ticketId: null, assigneeId: null });
  const [unreadCount, setUnreadCount] = useState(0);
  const [toasts, setToasts] = useState([]);

  const showToast = useCallback((message, type = 'info') => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev, { id, message, type }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 3600);
  }, []);

  const refreshUnread = useCallback(() => {
    if (!user) return;
    api.get('/notifications', { unreadOnly: 'true', limit: 1 })
      .then((res) => setUnreadCount(res.data?.unreadCount ?? 0))
      .catch(() => {});
  }, [user]);

  useEffect(() => {
    if (!user) {
      setActivePage('dashboard');
      setUnreadCount(0);
      return;
    }
    refreshUnread();
    const timer = setInterval(refreshUnread, 45000);
    return () => clearInterval(timer);
  }, [user, refreshUnread]);

  const navigate = (page, opts = {}) => {
    if (page === 'tickets') {
      setTicketIntent({
        create: Boolean(opts.create),
        ticketId: opts.ticketId || null,
        assigneeId: opts.assigneeId || null,
      });
    }
    setActivePage(page);
  };

  if (loading) {
    return (
      <div className="spinner-center" style={{ height: '100vh' }}>
        <div className="spinner" /> Initializing EITSOM...
      </div>
    );
  }

  return (
    <>
      {!user ? (
        <LoginPage onToast={showToast} />
      ) : (
        <Layout activePage={activePage} onNavigate={navigate} unreadCount={unreadCount}>
          {activePage === 'dashboard' && (
            <DashboardPage
              onNavigate={navigate}
              onOpenTicket={(id) => navigate('tickets', { ticketId: id })}
              onToast={showToast}
            />
          )}
          {activePage === 'tickets' && (
            <TicketsPage
              initialCreate={ticketIntent.create}
              initialTicketId={ticketIntent.ticketId}
              initialAssigneeId={ticketIntent.assigneeId}
              onClearIntent={() => setTicketIntent({ create: false, ticketId: null, assigneeId: null })}
              onNotifyChange={refreshUnread}
              onToast={showToast}
            />
          )}
          {activePage === 'assets' && (
            <AssetsPage onNotifyChange={refreshUnread} onToast={showToast} />
          )}
          {activePage === 'kb' && <KnowledgeBasePage onToast={showToast} />}
          {activePage === 'notifications' && (
            <NotificationsPage
              onOpenTicket={(id) => navigate('tickets', { ticketId: id })}
              onUnreadChange={setUnreadCount}
              onToast={showToast}
            />
          )}
          {activePage === 'profile' && <ProfilePage onToast={showToast} />}
          {activePage === 'employees' && isStaff && <EmployeesPage onToast={showToast} />}
          {activePage === 'technicians' && isStaff && (
            <TechniciansPage onNavigate={navigate} onToast={showToast} />
          )}
          {activePage === 'departments' && isStaff && <DepartmentsPage onToast={showToast} />}
          {activePage === 'reports' && isStaff && <ReportsPage onToast={showToast} />}
          {activePage === 'changes' && isStaff && <ChangesPage onToast={showToast} />}
          {activePage === 'admin' && isAdmin && (
            <AdminPanelPage onNavigate={navigate} onToast={showToast} />
          )}
          {activePage === 'users' && isStaff && <UsersPage onToast={showToast} />}
          {activePage === 'audit' && isAdmin && <AuditLogsPage onToast={showToast} />}
        </Layout>
      )}
      <ToastStack toasts={toasts} />
    </>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <AppShell />
    </AuthProvider>
  );
}
