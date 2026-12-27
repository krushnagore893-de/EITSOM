import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { HorizontalBars, SlaRing } from '../components/Charts';
import { StatusBadge } from '../components/StatusBadge';
import { Icons } from '../components/Icons';
import { formatDateTime, humanize } from '../utils/format';

export function DashboardPage({ onNavigate, onOpenTicket, onToast }) {
  const { isStaff } = useAuth();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    setLoading(true);
    try {
      const res = await api.get('/dashboard');
      setData(res.data);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  if (loading && !data) {
    return (
      <div className="spinner-center">
        <div className="spinner" /> Loading service desk analytics...
      </div>
    );
  }

  const kpis = data?.kpis || {};
  const recent = data?.recentTickets || [];

  return (
    <div>
      <div className="toolbar">
        <div>
          <span style={{ color: 'var(--text-secondary)', fontSize: 13.5 }}>
            Operational overview synced live from MySQL via JDBC.
          </span>
        </div>
        <div className="filters-row">
          <button type="button" className="btn btn-secondary btn-sm" onClick={load}>
            <Icons.Refresh /> Refresh
          </button>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            onClick={() => onNavigate('tickets', { create: true })}
          >
            <Icons.Plus /> New Ticket
          </button>
        </div>
      </div>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Total Tickets</div>
            <div className="kpi-value">{kpis.totalTickets ?? 0}</div>
            <div className="kpi-hint">{kpis.resolvedTickets ?? 0} resolved / closed</div>
          </div>
          <div className="kpi-icon blue"><Icons.Ticket /></div>
        </div>

        <div className="kpi-card">
          <div>
            <div className="kpi-label">Active Queue</div>
            <div className="kpi-value">
              {(kpis.openTickets ?? 0) + (kpis.inProgressTickets ?? 0) + (kpis.pendingTickets ?? 0)}
            </div>
            <div className="kpi-hint">
              {kpis.openTickets ?? 0} open &bull; {kpis.inProgressTickets ?? 0} in progress
            </div>
          </div>
          <div className="kpi-icon amber"><Icons.Clock /></div>
        </div>

        <div className="kpi-card">
          <div>
            <div className="kpi-label">Critical / SLA Breached</div>
            <div className="kpi-value">{kpis.slaBreached ?? 0}</div>
            <div className="kpi-hint">{kpis.criticalOpen ?? 0} critical open</div>
          </div>
          <div className="kpi-icon red"><Icons.Alert /></div>
        </div>

        <div className="kpi-card">
          <div>
            <div className="kpi-label">{isStaff ? 'Assets Tracked' : 'My Assets'}</div>
            <div className="kpi-value">{data?.totalAssets ?? 0}</div>
            <div className="kpi-hint">
              {isStaff
                ? `${data?.pendingChanges ?? 0} RFCs awaiting CAB`
                : `${data?.publishedArticles ?? 0} KB guides available`}
            </div>
          </div>
          <div className="kpi-icon purple"><Icons.Asset /></div>
        </div>
      </div>

      <div className="grid-dashboard-top">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Tickets by Status</h3>
            <span className="badge blue">Live</span>
          </div>
          <div className="card-body">
            <HorizontalBars items={data?.byStatus || []} emptyText="No tickets recorded yet." />
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">SLA Compliance Rate</h3>
            <span className="badge green">Avg {kpis.avgResolutionHours || 0}h MTTR</span>
          </div>
          <div className="card-body" style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-around', flexWrap: 'wrap', gap: 16 }}>
            <SlaRing percent={kpis.slaCompliance ?? 100} />
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 13 }}>
              <div><strong>{data?.publishedArticles ?? 0}</strong> Published KB Articles</div>
              {isStaff && <div><strong>{data?.pendingChanges ?? 0}</strong> Pending Change Requests</div>}
              {isStaff && <div><strong>{data?.activeUsers ?? 0}</strong> Active Directory Users</div>}
              <div><strong>{kpis.slaBreached ?? 0}</strong> Tickets Past SLA Target</div>
            </div>
          </div>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Breakdown by Priority</h3>
          </div>
          <div className="card-body">
            <HorizontalBars items={data?.byPriority || []} />
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Breakdown by Category</h3>
          </div>
          <div className="card-body">
            <HorizontalBars items={data?.byCategory || []} />
          </div>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Recently Updated Tickets</h3>
          <button type="button" className="btn btn-ghost btn-sm" onClick={() => onNavigate('tickets')}>
            View All &rarr;
          </button>
        </div>
        <div className="table-wrap">
          {recent.length === 0 ? (
            <div className="empty-state">
              <h3>No tickets yet</h3>
              <p>Create your first IT incident or service request to start tracking.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Ticket</th>
                  <th>Title</th>
                  <th>Category</th>
                  <th>Priority</th>
                  <th>Status</th>
                  <th>Assignee</th>
                  <th>Created</th>
                </tr>
              </thead>
              <tbody>
                {recent.map((t) => (
                  <tr
                    key={t.id}
                    className="clickable"
                    onClick={() => onOpenTicket(t.id)}
                  >
                    <td className="mono" style={{ fontWeight: 600, color: 'var(--primary)' }}>
                      {t.ticketNumber}
                    </td>
                    <td>
                      <div className="cell-title">{t.title}</div>
                      <div className="cell-sub">by {t.requesterName}</div>
                    </td>
                    <td>{humanize(t.category)}</td>
                    <td><StatusBadge value={t.priority} /></td>
                    <td><StatusBadge value={t.status} /></td>
                    <td>{t.assigneeName || <span style={{ color: 'var(--text-muted)' }}>Unassigned</span>}</td>
                    <td style={{ whiteSpace: 'nowrap', color: 'var(--text-secondary)', fontSize: 12.5 }}>
                      {formatDateTime(t.createdAt)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>
    </div>
  );
}
