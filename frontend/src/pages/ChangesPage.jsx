import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { formatDateTime, humanize, toDateTimeInputValue } from '../utils/format';

const CHANGE_TYPES = ['STANDARD', 'NORMAL', 'EMERGENCY'];
const RISK_LEVELS = ['LOW', 'MEDIUM', 'HIGH'];
const CHANGE_STATUSES = ['DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'IMPLEMENTED', 'ROLLED_BACK'];

const EMPTY_FORM = {
  title: '',
  description: '',
  changeType: 'NORMAL',
  riskLevel: 'MEDIUM',
  impact: 'MEDIUM',
  scheduledStart: '',
  scheduledEnd: '',
  rollbackPlan: '',
};

export function ChangesPage({ onToast }) {
  const { isAdmin } = useAuth();
  const [changes, setChanges] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filters, setFilters] = useState({ search: '', status: 'ALL', riskLevel: 'ALL' });
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [selected, setSelected] = useState(null);
  const [decisionNotes, setDecisionNotes] = useState('');
  const [saving, setSaving] = useState(false);

  const load = async (active = filters) => {
    setLoading(true);
    try {
      const res = await api.get('/changes', active);
      setChanges(res.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const res = await api.post('/changes', form);
      onToast(res.message || 'Change request submitted', 'success');
      setShowForm(false);
      setForm(EMPTY_FORM);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDecision = async (decision) => {
    if (!selected) return;
    setSaving(true);
    try {
      const res = await api.post(`/changes/${selected.id}/decision`, {
        decision,
        notes: decisionNotes,
      });
      setSelected(res.data);
      setDecisionNotes('');
      onToast(`RFC ${res.data.changeNumber} marked ${humanize(res.data.status)}`, 'success');
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (cr) => {
    if (!window.confirm(`Delete change request ${cr.changeNumber}?`)) return;
    try {
      await api.delete(`/changes/${cr.id}`);
      onToast(`Deleted ${cr.changeNumber}`, 'success');
      setSelected(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  return (
    <div>
      <div className="toolbar">
        <form
          className="filters-row"
          style={{ flex: 1 }}
          onSubmit={(e) => { e.preventDefault(); load(filters); }}
        >
          <div className="search-box">
            <Icons.Search />
            <input
              className="input"
              placeholder="Search CHG number or title..."
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value })}
            />
          </div>
          <select
            className="select inline"
            value={filters.status}
            onChange={(e) => {
              const next = { ...filters, status: e.target.value };
              setFilters(next);
              load(next);
            }}
          >
            <option value="ALL">All Statuses</option>
            {CHANGE_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
          </select>
          <select
            className="select inline"
            value={filters.riskLevel}
            onChange={(e) => {
              const next = { ...filters, riskLevel: e.target.value };
              setFilters(next);
              load(next);
            }}
          >
            <option value="ALL">All Risk Levels</option>
            {RISK_LEVELS.map((r) => <option key={r} value={r}>{humanize(r)}</option>)}
          </select>
          <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
        </form>

        <button type="button" className="btn btn-primary" onClick={() => setShowForm(true)}>
          <Icons.Plus /> Submit RFC
        </button>
      </div>

      <div className="card">
        <div className="table-wrap">
          {loading ? (
            <div className="spinner-center"><div className="spinner" /> Loading change requests...</div>
          ) : changes.length === 0 ? (
            <div className="empty-state">
              <h3>No change requests found</h3>
              <p>Submit a Request for Change (RFC) for CAB review.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>RFC #</th>
                  <th>Change Title</th>
                  <th>Type</th>
                  <th>Risk</th>
                  <th>Impact</th>
                  <th>Status</th>
                  <th>Maintenance Window</th>
                </tr>
              </thead>
              <tbody>
                {changes.map((c) => (
                  <tr
                    key={c.id}
                    className="clickable"
                    onClick={() => { setSelected(c); setDecisionNotes(c.approvalNotes || ''); }}
                  >
                    <td className="mono" style={{ fontWeight: 600, color: 'var(--primary)' }}>
                      {c.changeNumber}
                    </td>
                    <td>
                      <div className="cell-title">{c.title}</div>
                      <div className="cell-sub">Requested by {c.requestedByName}</div>
                    </td>
                    <td>{humanize(c.changeType)}</td>
                    <td><StatusBadge value={c.riskLevel} /></td>
                    <td><StatusBadge value={c.impact} /></td>
                    <td><StatusBadge value={c.status} /></td>
                    <td style={{ whiteSpace: 'nowrap', fontSize: 12.5 }}>
                      {formatDateTime(c.scheduledStart)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>

      {showForm && (
        <Modal
          title="Submit Request for Change (RFC)"
          size="lg"
          onClose={() => setShowForm(false)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setShowForm(false)}>Cancel</button>
              <button type="submit" form="rfc-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Submitting...' : 'Submit for CAB Approval'}
              </button>
            </>
          }
        >
          <form id="rfc-form" onSubmit={handleSubmit}>
            <div className="form-group">
              <label className="form-label">Change Title *</label>
              <input
                className="input"
                required
                placeholder="e.g., Upgrade core firewall PAN-OS patch"
                value={form.title}
                onChange={(e) => setForm({ ...form, title: e.target.value })}
              />
            </div>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Change Type</label>
                <select className="select" value={form.changeType} onChange={(e) => setForm({ ...form, changeType: e.target.value })}>
                  {CHANGE_TYPES.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Risk Level</label>
                <select className="select" value={form.riskLevel} onChange={(e) => setForm({ ...form, riskLevel: e.target.value })}>
                  {RISK_LEVELS.map((r) => <option key={r} value={r}>{humanize(r)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Business Impact</label>
                <select className="select" value={form.impact} onChange={(e) => setForm({ ...form, impact: e.target.value })}>
                  {RISK_LEVELS.map((r) => <option key={r} value={r}>{humanize(r)}</option>)}
                </select>
              </div>
              <div />
              <div className="form-group">
                <label className="form-label">Scheduled Start</label>
                <input
                  className="input"
                  type="datetime-local"
                  value={toDateTimeInputValue(form.scheduledStart) || form.scheduledStart}
                  onChange={(e) => setForm({ ...form, scheduledStart: e.target.value })}
                />
              </div>
              <div className="form-group">
                <label className="form-label">Scheduled End</label>
                <input
                  className="input"
                  type="datetime-local"
                  value={toDateTimeInputValue(form.scheduledEnd) || form.scheduledEnd}
                  onChange={(e) => setForm({ ...form, scheduledEnd: e.target.value })}
                />
              </div>
            </div>
            <div className="form-group">
              <label className="form-label">Implementation Plan &amp; Description *</label>
              <textarea
                className="textarea"
                required
                rows={3}
                value={form.description}
                onChange={(e) => setForm({ ...form, description: e.target.value })}
              />
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Rollback Plan</label>
              <textarea
                className="textarea"
                rows={2}
                placeholder="How will service be restored if deployment fails?"
                value={form.rollbackPlan}
                onChange={(e) => setForm({ ...form, rollbackPlan: e.target.value })}
              />
            </div>
          </form>
        </Modal>
      )}

      {selected && (
        <Modal
          title={`${selected.changeNumber} — ${selected.title}`}
          size="lg"
          onClose={() => setSelected(null)}
          footer={
            <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%' }}>
              <div>
                {isAdmin && (
                  <button type="button" className="btn btn-danger btn-sm" onClick={() => handleDelete(selected)}>
                    <Icons.Trash /> Delete
                  </button>
                )}
              </div>
              <button type="button" className="btn btn-secondary" onClick={() => setSelected(null)}>Close</button>
            </div>
          }
        >
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 14 }}>
            <StatusBadge value={selected.status} />
            <StatusBadge value={selected.changeType} />
            <StatusBadge value={selected.riskLevel} label={`Risk: ${humanize(selected.riskLevel)}`} />
            <StatusBadge value={selected.impact} label={`Impact: ${humanize(selected.impact)}`} />
          </div>

          <div className="kb-content-pre" style={{ marginBottom: 14 }}>{selected.description}</div>

          {selected.rollbackPlan && (
            <div className="meta-box" style={{ marginBottom: 14 }}>
              <strong>Rollback Plan</strong>
              <p style={{ margin: '6px 0 0', color: 'var(--text-secondary)', fontSize: 13 }}>
                {selected.rollbackPlan}
              </p>
            </div>
          )}

          <div className="meta-box" style={{ marginBottom: 16, fontSize: 13, display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: 8 }}>
            <div><strong>Requested By:</strong> {selected.requestedByName}</div>
            <div><strong>Approver:</strong> {selected.approvedByName || 'Pending CAB'}</div>
            <div><strong>Window Start:</strong> {formatDateTime(selected.scheduledStart)}</div>
            <div><strong>Window End:</strong> {formatDateTime(selected.scheduledEnd)}</div>
          </div>

          {isAdmin && (
            <div className="meta-box">
              <div style={{ fontWeight: 700, marginBottom: 8 }}>CAB Approval Decision</div>
              <textarea
                className="textarea"
                rows={2}
                placeholder="Add approval rationale or implementation verification notes..."
                value={decisionNotes}
                onChange={(e) => setDecisionNotes(e.target.value)}
              />
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 10 }}>
                <button type="button" className="btn btn-success btn-sm" disabled={saving} onClick={() => handleDecision('APPROVED')}>
                  Approve RFC
                </button>
                <button type="button" className="btn btn-danger btn-sm" disabled={saving} onClick={() => handleDecision('REJECTED')}>
                  Reject RFC
                </button>
                <button type="button" className="btn btn-primary btn-sm" disabled={saving} onClick={() => handleDecision('IMPLEMENTED')}>
                  Mark Implemented
                </button>
                <button type="button" className="btn btn-secondary btn-sm" disabled={saving} onClick={() => handleDecision('ROLLED_BACK')}>
                  Mark Rolled Back
                </button>
              </div>
            </div>
          )}
        </Modal>
      )}
    </div>
  );
}
