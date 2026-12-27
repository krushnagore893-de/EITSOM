import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { HorizontalBars, SlaRing } from '../components/Charts';
import { Icons } from '../components/Icons';
import { StatusBadge } from '../components/StatusBadge';
import { formatCurrency, formatDate, humanize } from '../utils/format';

function exportCsv(filename, headers, rows) {
  const escape = (v) => `"${String(v ?? '').replace(/"/g, '""')}"`;
  const csv = [headers.map(escape).join(','), ...rows.map((r) => r.map(escape).join(','))].join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

export function ReportsPage({ onToast }) {
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    setLoading(true);
    try {
      const res = await api.get('/reports');
      setReport(res.data);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  if (loading && !report) {
    return <div className="spinner-center"><div className="spinner" /> Generating enterprise analytics...</div>;
  }

  const ts = report?.ticketSummary || {};
  const as = report?.assetSummary || {};
  const depts = report?.departmentReports || [];
  const techs = report?.technicianPerformance || [];
  const expiring = report?.expiringWarranties || [];

  const downloadDeptCsv = () => {
    exportCsv(
      'eitsom-department-report.csv',
      ['Code', 'Department', 'Employees', 'Assets', 'Total Tickets', 'Pending', 'Resolved', 'SLA %'],
      depts.map((d) => [d.code, d.name, d.employees, d.assets, d.totalTickets, d.pendingTickets, d.resolvedTickets, d.slaCompliance])
    );
  };

  const downloadTechCsv = () => {
    exportCsv(
      'eitsom-technician-performance.csv',
      ['Technician', 'Email', 'Specialization', 'Active', 'Resolved', 'Total Assigned', 'Avg Hours', 'SLA %'],
      techs.map((t) => [t.fullName, t.email, t.specialization, t.activeTickets, t.resolvedTickets, t.totalAssigned, t.avgResolutionHours, t.slaCompliance])
    );
  };

  return (
    <div>
      <div className="toolbar">
        <span style={{ color: 'var(--text-secondary)', fontSize: 13.5 }}>
          Executive IT Service Desk, Asset Inventory &amp; Technician Performance Reports (live MySQL queries).
        </span>
        <div className="filters-row">
          <button type="button" className="btn btn-secondary btn-sm" onClick={downloadDeptCsv}>
            <Icons.Download /> Dept CSV
          </button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={downloadTechCsv}>
            <Icons.Download /> Tech CSV
          </button>
          <button type="button" className="btn btn-primary btn-sm" onClick={load}>
            <Icons.Refresh /> Refresh
          </button>
        </div>
      </div>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Total Tickets</div>
            <div className="kpi-value">{ts.total ?? 0}</div>
            <div className="kpi-hint">{ts.unassigned ?? 0} unassigned in queue</div>
          </div>
          <div className="kpi-icon blue"><Icons.Ticket /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Pending / Active</div>
            <div className="kpi-value">{(ts.open ?? 0) + (ts.inProgress ?? 0) + (ts.pending ?? 0)}</div>
            <div className="kpi-hint">{ts.open ?? 0} open &bull; {ts.inProgress ?? 0} active</div>
          </div>
          <div className="kpi-icon amber"><Icons.Clock /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Resolved &amp; Closed</div>
            <div className="kpi-value">{(ts.resolved ?? 0) + (ts.closed ?? 0)}</div>
            <div className="kpi-hint">Avg MTTR: {ts.avgResolutionHours || 0}h</div>
          </div>
          <div className="kpi-icon green"><Icons.CheckCircle /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Total Asset Value</div>
            <div className="kpi-value" style={{ fontSize: 22 }}>{formatCurrency(as.totalValue)}</div>
            <div className="kpi-hint">{as.total ?? 0} assets ({as.assigned ?? 0} assigned)</div>
          </div>
          <div className="kpi-icon purple"><Icons.Asset /></div>
        </div>
      </div>

      <div className="grid-dashboard-top">
        <div className="card">
          <div className="card-header"><h3 className="card-title">Assets by Type</h3></div>
          <div className="card-body">
            <HorizontalBars items={report?.assetsByType || []} emptyText="No assets recorded." />
          </div>
        </div>
        <div className="card">
          <div className="card-header"><h3 className="card-title">Overall SLA Compliance</h3></div>
          <div className="card-body" style={{ display: 'flex', justifyContent: 'space-around', alignItems: 'center', gap: 16 }}>
            <SlaRing percent={ts.slaCompliance ?? 100} />
            <div style={{ display: 'grid', gap: 8, fontSize: 13 }}>
              <div><strong>{as.inStock ?? 0}</strong> Assets In Stock</div>
              <div><strong>{as.maintenance ?? 0}</strong> In Maintenance</div>
              <div><strong>{as.retired ?? 0}</strong> Retired Assets</div>
              <div><strong>{ts.slaBreached ?? 0}</strong> SLA Breached Tickets</div>
            </div>
          </div>
        </div>
      </div>

      <div className="card" style={{ marginBottom: 20 }}>
        <div className="card-header"><h3 className="card-title">Department-wise Service &amp; Asset Report</h3></div>
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Department</th>
                <th>Employees</th>
                <th>Assets</th>
                <th>Total Tickets</th>
                <th>Pending</th>
                <th>Resolved</th>
                <th>SLA Met</th>
              </tr>
            </thead>
            <tbody>
              {depts.map((d) => (
                <tr key={d.id}>
                  <td className="mono" style={{ fontWeight: 600 }}>{d.code}</td>
                  <td style={{ fontWeight: 600 }}>{d.name}</td>
                  <td>{d.employees}</td>
                  <td>{d.assets}</td>
                  <td>{d.totalTickets}</td>
                  <td>{d.pendingTickets}</td>
                  <td>{d.resolvedTickets}</td>
                  <td>
                    <span className={`badge ${d.slaCompliance >= 90 ? 'green' : d.slaCompliance >= 75 ? 'amber' : 'red'}`}>
                      {d.slaCompliance}%
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <div className="card" style={{ marginBottom: 20 }}>
        <div className="card-header"><h3 className="card-title">Technician Performance Report</h3></div>
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th>Technician</th>
                <th>Specialization</th>
                <th>Availability</th>
                <th>Active</th>
                <th>Resolved</th>
                <th>Avg MTTR</th>
                <th>SLA %</th>
              </tr>
            </thead>
            <tbody>
              {techs.map((t) => (
                <tr key={t.userId}>
                  <td>
                    <div className="cell-title">{t.fullName}</div>
                    <div className="cell-sub">{t.email}</div>
                  </td>
                  <td>{humanize(t.specialization)}</td>
                  <td><StatusBadge value={t.availability} /></td>
                  <td>{t.activeTickets} / {t.maxActiveTickets}</td>
                  <td><strong>{t.resolvedTickets}</strong></td>
                  <td>{t.avgResolutionHours || 0}h</td>
                  <td>
                    <span className={`badge ${t.slaCompliance >= 90 ? 'green' : t.slaCompliance >= 75 ? 'amber' : 'red'}`}>
                      {t.slaCompliance}%
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {expiring.length > 0 && (
        <div className="card">
          <div className="card-header"><h3 className="card-title">Upcoming Warranty Expirations (Next 180 Days)</h3></div>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr><th>Tag</th><th>Asset</th><th>Type</th><th>Assigned To</th><th>Expiry Date</th></tr>
              </thead>
              <tbody>
                {expiring.map((a) => (
                  <tr key={a.id}>
                    <td className="mono">{a.assetTag}</td>
                    <td style={{ fontWeight: 600 }}>{a.name}</td>
                    <td>{humanize(a.assetType)}</td>
                    <td>{a.assignedToName || 'Unassigned'}</td>
                    <td><span className="badge amber">{formatDate(a.warrantyExpiry)}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
