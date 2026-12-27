import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { formatCurrency, formatDate, formatDateTime, humanize, toDateInputValue } from '../utils/format';

const ASSET_TYPES = [
  'LAPTOP', 'DESKTOP', 'MONITOR', 'KEYBOARD', 'MOUSE', 'PRINTER',
  'SERVER', 'NETWORK', 'MOBILE', 'LICENSE', 'PERIPHERAL',
];
const ASSET_STATUSES = ['IN_STOCK', 'ASSIGNED', 'MAINTENANCE', 'RETIRED'];

const EMPTY_FORM = {
  assetTag: '',
  name: '',
  assetType: 'LAPTOP',
  manufacturer: '',
  model: '',
  serialNumber: '',
  status: 'IN_STOCK',
  assignedTo: '',
  departmentId: '',
  location: '',
  purchaseDate: '',
  warrantyExpiry: '',
  cost: '',
  notes: '',
};

export function AssetsPage({ onNotifyChange, onToast }) {
  const { isStaff, isAdmin } = useAuth();
  const [assets, setAssets] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [users, setUsers] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filters, setFilters] = useState({ search: '', type: 'ALL', status: 'ALL' });

  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [assignModal, setAssignModal] = useState(null);
  const [assignForm, setAssignForm] = useState({ employeeId: '', condition: 'Good', notes: '' });
  const [unassignModal, setUnassignModal] = useState(null);
  const [unassignForm, setUnassignForm] = useState({ conditionOnReturn: 'Good', newStatus: 'IN_STOCK', notes: '' });
  const [historyModal, setHistoryModal] = useState(null);
  const [history, setHistory] = useState([]);
  const [saving, setSaving] = useState(false);

  const load = async (activeFilters = filters) => {
    setLoading(true);
    try {
      const res = await api.get('/assets', activeFilters);
      setAssets(res.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    if (isStaff) {
      api.get('/employees').then((r) => setEmployees(r.data || [])).catch(() => {});
      api.get('/users').then((r) => setUsers(r.data || [])).catch(() => {});
      api.get('/departments').then((r) => setDepartments(r.data || [])).catch(() => {});
    }
  }, [isStaff]);

  const openNew = () => {
    setForm(EMPTY_FORM);
    setEditing('new');
  };

  const openEdit = (a) => {
    setForm({
      assetTag: a.assetTag || '',
      name: a.name || '',
      assetType: a.assetType || 'LAPTOP',
      manufacturer: a.manufacturer || '',
      model: a.model || '',
      serialNumber: a.serialNumber || '',
      status: a.status || 'IN_STOCK',
      assignedTo: a.assignedTo || '',
      departmentId: a.departmentId || '',
      location: a.location || '',
      purchaseDate: toDateInputValue(a.purchaseDate),
      warrantyExpiry: toDateInputValue(a.warrantyExpiry),
      cost: a.cost ?? '',
      notes: a.notes || '',
    });
    setEditing(a);
  };

  const openHistory = async (a) => {
    setHistoryModal(a);
    setHistory([]);
    try {
      const res = await api.get(`/assets/${a.id}/assignments`);
      setHistory(res.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        ...form,
        assignedTo: form.assignedTo ? Number(form.assignedTo) : null,
        departmentId: form.departmentId ? Number(form.departmentId) : null,
      };
      if (editing === 'new') {
        const res = await api.post('/assets', payload);
        onToast(res.message || 'Asset registered', 'success');
      } else {
        await api.put(`/assets/${editing.id}`, payload);
        onToast('Asset updated', 'success');
      }
      setEditing(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleAssign = async (e) => {
    e.preventDefault();
    if (!assignModal || !assignForm.employeeId) return;
    setSaving(true);
    try {
      await api.post(`/assets/${assignModal.id}/assign`, {
        employeeId: Number(assignForm.employeeId),
        condition: assignForm.condition,
        notes: assignForm.notes,
      });
      onToast(`Assigned ${assignModal.assetTag}`, 'success');
      setAssignModal(null);
      onNotifyChange?.();
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleUnassign = async (e) => {
    e.preventDefault();
    if (!unassignModal) return;
    setSaving(true);
    try {
      await api.post(`/assets/${unassignModal.id}/unassign`, unassignForm);
      onToast(`Unassigned ${unassignModal.assetTag}`, 'success');
      setUnassignModal(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (a) => {
    if (!window.confirm(`Delete asset ${a.assetTag}?`)) return;
    try {
      await api.delete(`/assets/${a.id}`);
      onToast(`Deleted ${a.assetTag}`, 'success');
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
              placeholder="Search tag, name, serial, model..."
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value })}
            />
          </div>
          <select
            className="select inline"
            value={filters.type}
            onChange={(e) => {
              const next = { ...filters, type: e.target.value };
              setFilters(next);
              load(next);
            }}
          >
            <option value="ALL">All Types</option>
            {ASSET_TYPES.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
          </select>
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
            {ASSET_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
          </select>
          <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
        </form>

        {isStaff && (
          <button type="button" className="btn btn-primary" onClick={openNew}>
            <Icons.Plus /> Add Asset
          </button>
        )}
      </div>

      <div className="card">
        <div className="table-wrap">
          {loading ? (
            <div className="spinner-center"><div className="spinner" /> Loading assets...</div>
          ) : assets.length === 0 ? (
            <div className="empty-state">
              <h3>No IT assets found</h3>
              <p>{isStaff ? 'Register laptops, desktops, monitors, keyboards, mice, or printers.' : 'No devices are currently assigned to you.'}</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Asset Tag</th>
                  <th>Asset / Model</th>
                  <th>Type</th>
                  <th>Status</th>
                  <th>Assigned To</th>
                  <th>Warranty</th>
                  <th>Cost</th>
                  {isStaff && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {assets.map((a) => (
                  <tr key={a.id}>
                    <td className="mono" style={{ fontWeight: 600 }}>{a.assetTag}</td>
                    <td>
                      <div className="cell-title">{a.name}</div>
                      <div className="cell-sub">
                        {[a.manufacturer, a.model].filter(Boolean).join(' ') || '—'}
                        {a.serialNumber ? ` · SN: ${a.serialNumber}` : ''}
                      </div>
                    </td>
                    <td>{humanize(a.assetType)}</td>
                    <td><StatusBadge value={a.status} /></td>
                    <td>
                      <div>{a.assignedToName || <span style={{ color: 'var(--text-muted)' }}>Unassigned</span>}</div>
                      <div className="cell-sub">{a.departmentName || a.location || ''}</div>
                    </td>
                    <td style={{ whiteSpace: 'nowrap', fontSize: 12.5 }}>{formatDate(a.warrantyExpiry)}</td>
                    <td className="mono">{formatCurrency(a.cost)}</td>
                    {isStaff && (
                      <td>
                        <div className="actions-cell">
                          {a.assignedTo ? (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => {
                                setUnassignForm({ conditionOnReturn: 'Good', newStatus: 'IN_STOCK', notes: '' });
                                setUnassignModal(a);
                              }}
                            >
                              Unassign
                            </button>
                          ) : (
                            <button
                              type="button"
                              className="btn btn-primary btn-sm"
                              onClick={() => {
                                setAssignForm({ employeeId: '', condition: 'Good', notes: '' });
                                setAssignModal(a);
                              }}
                            >
                              Assign
                            </button>
                          )}
                          <button type="button" className="btn btn-ghost btn-sm" onClick={() => openHistory(a)} title="Assignment History">
                            <Icons.History />
                          </button>
                          <button type="button" className="btn btn-ghost btn-sm" onClick={() => openEdit(a)} title="Edit">
                            <Icons.Edit />
                          </button>
                          {isAdmin && (
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm"
                              style={{ color: 'var(--danger)' }}
                              onClick={() => handleDelete(a)}
                              title="Delete"
                            >
                              <Icons.Trash />
                            </button>
                          )}
                        </div>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>

      {assignModal && (
        <Modal
          title={`Assign ${assignModal.assetTag} — ${assignModal.name}`}
          onClose={() => setAssignModal(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setAssignModal(null)}>Cancel</button>
              <button type="submit" form="assign-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Assigning...' : 'Confirm Assignment'}
              </button>
            </>
          }
        >
          <form id="assign-form" onSubmit={handleAssign}>
            <div className="form-group">
              <label className="form-label">Select Employee *</label>
              <select className="select" required value={assignForm.employeeId} onChange={(e) => setAssignForm({ ...assignForm, employeeId: e.target.value })}>
                <option value="">Choose an employee...</option>
                {employees.map((emp) => (
                  <option key={emp.id} value={emp.id}>
                    {emp.employeeCode} — {emp.fullName} ({emp.departmentName || 'No Dept'})
                  </option>
                ))}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label">Condition on Assignment</label>
              <select className="select" value={assignForm.condition} onChange={(e) => setAssignForm({ ...assignForm, condition: e.target.value })}>
                <option value="New">New</option>
                <option value="Good">Good</option>
                <option value="Fair">Fair</option>
                <option value="Refurbished">Refurbished</option>
              </select>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Notes</label>
              <textarea className="textarea" rows={2} placeholder="Accessories included, charger, etc." value={assignForm.notes} onChange={(e) => setAssignForm({ ...assignForm, notes: e.target.value })} />
            </div>
          </form>
        </Modal>
      )}

      {unassignModal && (
        <Modal
          title={`Unassign ${unassignModal.assetTag}`}
          onClose={() => setUnassignModal(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setUnassignModal(null)}>Cancel</button>
              <button type="submit" form="unassign-form" className="btn btn-danger" disabled={saving}>
                {saving ? 'Processing...' : 'Confirm Return'}
              </button>
            </>
          }
        >
          <form id="unassign-form" onSubmit={handleUnassign}>
            <p style={{ marginTop: 0, fontSize: 13.5, color: 'var(--text-secondary)' }}>
              Currently assigned to <strong>{unassignModal.assignedToName}</strong>.
            </p>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Return Condition</label>
                <select className="select" value={unassignForm.conditionOnReturn} onChange={(e) => setUnassignForm({ ...unassignForm, conditionOnReturn: e.target.value })}>
                  <option value="Good">Good</option>
                  <option value="Fair">Fair</option>
                  <option value="Damaged">Damaged</option>
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">New Asset Status</label>
                <select className="select" value={unassignForm.newStatus} onChange={(e) => setUnassignForm({ ...unassignForm, newStatus: e.target.value })}>
                  <option value="IN_STOCK">In Stock</option>
                  <option value="MAINTENANCE">Maintenance</option>
                  <option value="RETIRED">Retired</option>
                </select>
              </div>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Return Notes</label>
              <textarea className="textarea" rows={2} value={unassignForm.notes} onChange={(e) => setUnassignForm({ ...unassignForm, notes: e.target.value })} />
            </div>
          </form>
        </Modal>
      )}

      {historyModal && (
        <Modal
          title={`Assignment History — ${historyModal.assetTag}`}
          size="lg"
          onClose={() => setHistoryModal(null)}
          footer={<button type="button" className="btn btn-secondary" onClick={() => setHistoryModal(null)}>Close</button>}
        >
          {history.length === 0 ? (
            <div className="empty-state">
              <h3>No assignment history yet</h3>
              <p>Assignments and returns are recorded automatically in MySQL.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Assigned At</th>
                  <th>Returned At</th>
                  <th>Condition</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {history.map((h) => (
                  <tr key={h.id}>
                    <td>
                      <div className="cell-title">{h.employeeName}</div>
                      <div className="cell-sub mono">{h.employeeCode}</div>
                    </td>
                    <td style={{ fontSize: 12.5 }}>{formatDateTime(h.assignedAt)}</td>
                    <td style={{ fontSize: 12.5 }}>{formatDateTime(h.unassignedAt)}</td>
                    <td style={{ fontSize: 12.5 }}>
                      Out: {h.conditionOnAssign || '—'}
                      {h.conditionOnReturn ? ` / In: ${h.conditionOnReturn}` : ''}
                    </td>
                    <td><StatusBadge value={h.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </Modal>
      )}

      {editing && (
        <Modal
          title={editing === 'new' ? 'Register New IT Asset' : `Edit ${editing.assetTag}`}
          size="lg"
          onClose={() => setEditing(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
              <button type="submit" form="asset-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Asset'}
              </button>
            </>
          }
        >
          <form id="asset-form" onSubmit={handleSave}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Asset Tag *</label>
                <input className="input mono" required placeholder="AST-MON-002" value={form.assetTag} onChange={(e) => setForm({ ...form, assetTag: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Asset Name *</label>
                <input className="input" required placeholder="Dell UltraSharp 27 Monitor" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Type</label>
                <select className="select" value={form.assetType} onChange={(e) => setForm({ ...form, assetType: e.target.value })}>
                  {ASSET_TYPES.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Status</label>
                <select className="select" value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                  {ASSET_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Manufacturer</label>
                <input className="input" value={form.manufacturer} onChange={(e) => setForm({ ...form, manufacturer: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Model</label>
                <input className="input" value={form.model} onChange={(e) => setForm({ ...form, model: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Serial Number</label>
                <input className="input mono" value={form.serialNumber} onChange={(e) => setForm({ ...form, serialNumber: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Location</label>
                <input className="input" placeholder="HQ - Floor 5" value={form.location} onChange={(e) => setForm({ ...form, location: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Assigned To</label>
                <select className="select" value={form.assignedTo} onChange={(e) => setForm({ ...form, assignedTo: e.target.value })}>
                  <option value="">Unassigned</option>
                  {users.map((u) => <option key={u.id} value={u.id}>{u.fullName}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Department</label>
                <select className="select" value={form.departmentId} onChange={(e) => setForm({ ...form, departmentId: e.target.value })}>
                  <option value="">None</option>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Purchase Date</label>
                <input className="input" type="date" value={form.purchaseDate} onChange={(e) => setForm({ ...form, purchaseDate: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Warranty Expiry</label>
                <input className="input" type="date" value={form.warrantyExpiry} onChange={(e) => setForm({ ...form, warrantyExpiry: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Cost (USD)</label>
                <input className="input" type="number" step="0.01" min="0" value={form.cost} onChange={(e) => setForm({ ...form, cost: e.target.value })} />
              </div>
              <div className="form-group full" style={{ marginBottom: 0 }}>
                <label className="form-label">Notes</label>
                <textarea className="textarea" rows={2} value={form.notes} onChange={(e) => setForm({ ...form, notes: e.target.value })} />
              </div>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
