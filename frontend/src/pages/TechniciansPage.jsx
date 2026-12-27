import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { getInitials, humanize } from '../utils/format';

const SPECS = ['HARDWARE', 'SOFTWARE', 'NETWORK', 'SECURITY', 'CLOUD', 'GENERAL'];
const LEVELS = ['L1', 'L2', 'L3'];
const AVAILS = ['AVAILABLE', 'BUSY', 'OFFLINE'];

const EMPTY_FORM = {
  employeeCode: '',
  fullName: '',
  email: '',
  password: '',
  phone: '',
  departmentId: '',
  specialization: 'GENERAL',
  skillLevel: 'L2',
  availability: 'AVAILABLE',
  maxActiveTickets: 15,
};

export function TechniciansPage({ onNavigate, onToast }) {
  const { isAdmin } = useAuth();
  const [techs, setTechs] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filters, setFilters] = useState({ search: '', specialization: 'ALL', availability: 'ALL' });
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  const load = async (active = filters) => {
    setLoading(true);
    try {
      const [tRes, dRes] = await Promise.all([
        api.get('/technicians', active),
        api.get('/departments'),
      ]);
      setTechs(tRes.data || []);
      setDepartments(dRes.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        ...form,
        departmentId: form.departmentId ? Number(form.departmentId) : null,
        maxActiveTickets: Number(form.maxActiveTickets) || 15,
      };
      if (editing === 'new') {
        const res = await api.post('/technicians', payload);
        onToast(res.message || 'Technician added', 'success');
      } else {
        delete payload.password;
        await api.put(`/technicians/${editing.id}`, payload);
        onToast('Technician updated', 'success');
      }
      setEditing(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const totalActive = techs.reduce((s, t) => s + (t.activeTickets || 0), 0);
  const totalResolved = techs.reduce((s, t) => s + (t.resolvedTickets || 0), 0);
  const availableCount = techs.filter((t) => t.availability === 'AVAILABLE').length;

  return (
    <div>
      <div className="kpi-grid" style={{ gridTemplateColumns: 'repeat(4, minmax(0, 1fr))' }}>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Total Technicians</div>
            <div className="kpi-value">{techs.length}</div>
          </div>
          <div className="kpi-icon blue"><Icons.Wrench /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Available Now</div>
            <div className="kpi-value">{availableCount}</div>
          </div>
          <div className="kpi-icon green"><Icons.CheckCircle /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Active Workload</div>
            <div className="kpi-value">{totalActive}</div>
          </div>
          <div className="kpi-icon amber"><Icons.Clock /></div>
        </div>
        <div className="kpi-card">
          <div>
            <div className="kpi-label">Tickets Resolved</div>
            <div className="kpi-value">{totalResolved}</div>
          </div>
          <div className="kpi-icon purple"><Icons.Ticket /></div>
        </div>
      </div>

      <div className="toolbar">
        <form className="filters-row" style={{ flex: 1 }} onSubmit={(e) => { e.preventDefault(); load(filters); }}>
          <div className="search-box">
            <Icons.Search />
            <input
              className="input"
              placeholder="Search name, code, email..."
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value })}
            />
          </div>
          <select
            className="select inline"
            value={filters.specialization}
            onChange={(e) => {
              const next = { ...filters, specialization: e.target.value };
              setFilters(next);
              load(next);
            }}
          >
            <option value="ALL">All Specializations</option>
            {SPECS.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
          </select>
          <select
            className="select inline"
            value={filters.availability}
            onChange={(e) => {
              const next = { ...filters, availability: e.target.value };
              setFilters(next);
              load(next);
            }}
          >
            <option value="ALL">All Availability</option>
            {AVAILS.map((a) => <option key={a} value={a}>{humanize(a)}</option>)}
          </select>
          <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
        </form>

        {isAdmin && (
          <button type="button" className="btn btn-primary" onClick={() => { setForm(EMPTY_FORM); setEditing('new'); }}>
            <Icons.Plus /> Add Technician
          </button>
        )}
      </div>

      <div className="card">
        <div className="table-wrap">
          {loading ? (
            <div className="spinner-center"><div className="spinner" /> Loading technicians...</div>
          ) : techs.length === 0 ? (
            <div className="empty-state">
              <h3>No technicians found</h3>
              <p>Add a support engineer or run <span className="mono">database/upgrade_v2.sql</span>.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Technician</th>
                  <th>Specialization</th>
                  <th>Tier</th>
                  <th>Availability</th>
                  <th>Workload Capacity</th>
                  <th>Resolved</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {techs.map((t) => {
                  const pct = Math.min(100, Math.round(((t.activeTickets || 0) / Math.max(1, t.maxActiveTickets || 15)) * 100));
                  const barColor = pct >= 85 ? '#dc2626' : pct >= 60 ? '#d97706' : '#059669';
                  return (
                    <tr key={t.id}>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                          <div className="avatar sm">{getInitials(t.fullName)}</div>
                          <div>
                            <div className="cell-title">{t.fullName}</div>
                            <div className="cell-sub">{t.employeeCode} &bull; {t.departmentName || t.email}</div>
                          </div>
                        </div>
                      </td>
                      <td>{humanize(t.specialization)}</td>
                      <td><span className="badge gray mono">{t.skillLevel}</span></td>
                      <td><StatusBadge value={t.availability} /></td>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                          <div className="workload-track">
                            <div className="workload-fill" style={{ width: `${pct}%`, background: barColor }} />
                          </div>
                          <span className="mono" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>
                            {t.activeTickets}/{t.maxActiveTickets}
                          </span>
                        </div>
                      </td>
                      <td><strong>{t.resolvedTickets}</strong></td>
                      <td>
                        <div className="actions-cell">
                          {isAdmin && (
                            <>
                              <button
                                type="button"
                                className="btn btn-secondary btn-sm"
                                onClick={() => onNavigate('tickets', { assigneeId: String(t.userId) })}
                              >
                                View Queue
                              </button>
                              <button
                                type="button"
                                className="btn btn-ghost btn-sm"
                                onClick={() => {
                                  setForm({
                                    employeeCode: t.employeeCode || '',
                                    fullName: t.fullName || '',
                                    email: t.email || '',
                                    password: '',
                                    phone: t.phone || '',
                                    departmentId: t.departmentId || '',
                                    specialization: t.specialization || 'GENERAL',
                                    skillLevel: t.skillLevel || 'L2',
                                    availability: t.availability || 'AVAILABLE',
                                    maxActiveTickets: t.maxActiveTickets || 15,
                                  });
                                  setEditing(t);
                                }}
                                title="Edit"
                              >
                                <Icons.Edit />
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
        </div>
      </div>

      {editing && (
        <Modal
          title={editing === 'new' ? 'Add Technician' : `Edit ${editing.fullName}`}
          onClose={() => setEditing(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
              <button type="submit" form="tech-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Technician'}
              </button>
            </>
          }
        >
          <form id="tech-form" onSubmit={handleSave}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Full Name *</label>
                <input className="input" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Technician Code (auto if blank)</label>
                <input className="input mono" placeholder="TECH-0101" value={form.employeeCode} onChange={(e) => setForm({ ...form, employeeCode: e.target.value })} disabled={editing !== 'new'} />
              </div>
              {editing === 'new' && (
                <>
                  <div className="form-group">
                    <label className="form-label">Work Email *</label>
                    <input className="input" type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
                  </div>
                  <div className="form-group">
                    <label className="form-label">Initial Password *</label>
                    <input className="input" type="password" required minLength={8} value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
                  </div>
                </>
              )}
              <div className="form-group">
                <label className="form-label">Department</label>
                <select className="select" value={form.departmentId} onChange={(e) => setForm({ ...form, departmentId: e.target.value })}>
                  <option value="">None</option>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Phone</label>
                <input className="input" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Specialization</label>
                <select className="select" value={form.specialization} onChange={(e) => setForm({ ...form, specialization: e.target.value })}>
                  {SPECS.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Skill Level</label>
                <select className="select" value={form.skillLevel} onChange={(e) => setForm({ ...form, skillLevel: e.target.value })}>
                  {LEVELS.map((l) => <option key={l} value={l}>{l}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Availability</label>
                <select className="select" value={form.availability} onChange={(e) => setForm({ ...form, availability: e.target.value })}>
                  {AVAILS.map((a) => <option key={a} value={a}>{humanize(a)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Max Active Tickets</label>
                <input className="input" type="number" min="1" max="100" value={form.maxActiveTickets} onChange={(e) => setForm({ ...form, maxActiveTickets: e.target.value })} />
              </div>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
