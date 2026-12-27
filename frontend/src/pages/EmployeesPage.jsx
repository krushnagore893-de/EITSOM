import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, getInitials, humanize, toDateInputValue } from '../utils/format';

const EMPTY_FORM = {
  employeeCode: '',
  fullName: '',
  email: '',
  password: '',
  role: 'EMPLOYEE',
  departmentId: '',
  designation: '',
  phone: '',
  officeLocation: '',
  hireDate: '',
  employmentStatus: 'ACTIVE',
};

export function EmployeesPage({ onToast }) {
  const { isAdmin } = useAuth();
  const [employees, setEmployees] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filters, setFilters] = useState({ search: '', departmentId: 'ALL', status: 'ALL' });
  const [editing, setEditing] = useState(null); // null | 'new' | employee
  const [viewing, setViewing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  const load = async (active = filters) => {
    setLoading(true);
    try {
      const [empRes, deptRes] = await Promise.all([
        api.get('/employees', active),
        api.get('/departments'),
      ]);
      setEmployees(empRes.data || []);
      setDepartments(deptRes.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const openNew = () => {
    setForm(EMPTY_FORM);
    setEditing('new');
  };

  const openEdit = (emp) => {
    setForm({
      employeeCode: emp.employeeCode || '',
      fullName: emp.fullName || '',
      email: emp.email || '',
      password: '',
      role: emp.role || 'EMPLOYEE',
      departmentId: emp.departmentId || '',
      designation: emp.designation || '',
      phone: emp.phone || '',
      officeLocation: emp.officeLocation || '',
      hireDate: toDateInputValue(emp.hireDate),
      employmentStatus: emp.employmentStatus || 'ACTIVE',
    });
    setEditing(emp);
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        ...form,
        departmentId: form.departmentId ? Number(form.departmentId) : null,
      };
      if (editing === 'new') {
        const res = await api.post('/employees', payload);
        onToast(res.message || 'Employee added', 'success');
      } else {
        delete payload.password;
        await api.put(`/employees/${editing.id}`, payload);
        onToast('Employee updated', 'success');
      }
      setEditing(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (emp) => {
    if (!window.confirm(`Delete employee ${emp.fullName} (${emp.employeeCode})?`)) return;
    try {
      await api.delete(`/employees/${emp.id}`);
      onToast(`Deleted ${emp.employeeCode}`, 'success');
      setViewing(null);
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
              placeholder="Search code, name, email, role..."
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value })}
            />
          </div>
          <select
            className="select inline"
            value={filters.departmentId}
            onChange={(e) => {
              const next = { ...filters, departmentId: e.target.value };
              setFilters(next);
              load(next);
            }}
          >
            <option value="ALL">All Departments</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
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
            <option value="ACTIVE">Active</option>
            <option value="ON_LEAVE">On Leave</option>
            <option value="TERMINATED">Terminated</option>
          </select>
          <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
        </form>

        {isAdmin && (
          <button type="button" className="btn btn-primary" onClick={openNew}>
            <Icons.Plus /> Add Employee
          </button>
        )}
      </div>

      <div className="card">
        <div className="table-wrap">
          {loading ? (
            <div className="spinner-center"><div className="spinner" /> Loading employees...</div>
          ) : employees.length === 0 ? (
            <div className="empty-state">
              <h3>No employees found</h3>
              <p>Try clearing your filters or run <span className="mono">database/upgrade_v2.sql</span> if migrating from v1.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Emp Code</th>
                  <th>Employee</th>
                  <th>Department</th>
                  <th>Role</th>
                  <th>Assets / Tickets</th>
                  <th>Status</th>
                  {isAdmin && <th>Actions</th>}
                </tr>
              </thead>
              <tbody>
                {employees.map((emp) => (
                  <tr key={emp.id} className="clickable" onClick={() => setViewing(emp)}>
                    <td className="mono" style={{ fontWeight: 600, color: 'var(--primary)' }}>
                      {emp.employeeCode}
                    </td>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                        <div className="avatar sm">{getInitials(emp.fullName)}</div>
                        <div>
                          <div className="cell-title">{emp.fullName}</div>
                          <div className="cell-sub">{emp.designation || emp.email}</div>
                        </div>
                      </div>
                    </td>
                    <td>
                      <div>{emp.departmentName || '—'}</div>
                      <div className="cell-sub">{emp.officeLocation || ''}</div>
                    </td>
                    <td><StatusBadge value={emp.role} /></td>
                    <td style={{ fontSize: 12.5 }}>
                      <strong>{emp.assignedAssetCount}</strong> assets &bull; <strong>{emp.ticketCount}</strong> tickets
                    </td>
                    <td><StatusBadge value={emp.employmentStatus} /></td>
                    {isAdmin && (
                      <td onClick={(e) => e.stopPropagation()}>
                        <div className="actions-cell">
                          <button type="button" className="btn btn-ghost btn-sm" onClick={() => openEdit(emp)} title="Edit">
                            <Icons.Edit />
                          </button>
                          <button type="button" className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => handleDelete(emp)} title="Delete">
                            <Icons.Trash />
                          </button>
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

      {viewing && (
        <Modal
          title={`${viewing.employeeCode} — ${viewing.fullName}`}
          onClose={() => setViewing(null)}
          footer={
            <>
              {isAdmin && (
                <button type="button" className="btn btn-primary btn-sm" onClick={() => { openEdit(viewing); setViewing(null); }}>
                  <Icons.Edit /> Edit Employee
                </button>
              )}
              <button type="button" className="btn btn-secondary" onClick={() => setViewing(null)}>Close</button>
            </>
          }
        >
          <div className="profile-header">
            <div className="avatar lg">{getInitials(viewing.fullName)}</div>
            <div>
              <h3 style={{ margin: '0 0 4px', fontSize: 18 }}>{viewing.fullName}</h3>
              <div style={{ color: 'var(--text-secondary)', fontSize: 13.5, marginBottom: 6 }}>
                {viewing.designation || 'Team Member'} &bull; {viewing.email}
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <StatusBadge value={viewing.role} />
                <StatusBadge value={viewing.employmentStatus} />
              </div>
            </div>
          </div>
          <div className="form-grid" style={{ fontSize: 13.5 }}>
            <div><strong>Employee Code:</strong> <span className="mono">{viewing.employeeCode}</span></div>
            <div><strong>Department:</strong> {viewing.departmentName || '—'}</div>
            <div><strong>Phone:</strong> {viewing.phone || '—'}</div>
            <div><strong>Office Location:</strong> {viewing.officeLocation || '—'}</div>
            <div><strong>Hire Date:</strong> {formatDate(viewing.hireDate)}</div>
            <div><strong>Assigned Assets:</strong> {viewing.assignedAssetCount}</div>
            <div><strong>Tickets Raised:</strong> {viewing.ticketCount}</div>
          </div>
        </Modal>
      )}

      {editing && (
        <Modal
          title={editing === 'new' ? 'Add New Employee' : `Edit ${editing.employeeCode}`}
          size="lg"
          onClose={() => setEditing(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
              <button type="submit" form="emp-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Employee'}
              </button>
            </>
          }
        >
          <form id="emp-form" onSubmit={handleSave}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Employee Code (auto if blank)</label>
                <input className="input mono" placeholder="EMP-0101" value={form.employeeCode} onChange={(e) => setForm({ ...form, employeeCode: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Full Name *</label>
                <input className="input" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Work Email *</label>
                <input className="input" type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
              </div>
              {editing === 'new' && (
                <div className="form-group">
                  <label className="form-label">Initial Password *</label>
                  <input className="input" type="password" required minLength={8} placeholder="Min 8 characters" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
                </div>
              )}
              <div className="form-group">
                <label className="form-label">Role</label>
                <select className="select" value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
                  <option value="EMPLOYEE">Employee</option>
                  <option value="TECHNICIAN">Technician</option>
                  <option value="ADMIN">Admin</option>
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Department</label>
                <select className="select" value={form.departmentId} onChange={(e) => setForm({ ...form, departmentId: e.target.value })}>
                  <option value="">Unassigned</option>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Designation</label>
                <input className="input" placeholder="e.g., Senior Analyst" value={form.designation} onChange={(e) => setForm({ ...form, designation: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Phone</label>
                <input className="input" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Office Location</label>
                <input className="input" placeholder="HQ - Floor 4" value={form.officeLocation} onChange={(e) => setForm({ ...form, officeLocation: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Hire Date</label>
                <input className="input" type="date" value={form.hireDate} onChange={(e) => setForm({ ...form, hireDate: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Employment Status</label>
                <select className="select" value={form.employmentStatus} onChange={(e) => setForm({ ...form, employmentStatus: e.target.value })}>
                  <option value="ACTIVE">Active</option>
                  <option value="ON_LEAVE">On Leave</option>
                  <option value="TERMINATED">Terminated</option>
                </select>
              </div>
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
