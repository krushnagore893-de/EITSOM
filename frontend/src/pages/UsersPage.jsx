import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { formatDateTime, getInitials, humanize } from '../utils/format';

const EMPTY_USER = {
  fullName: '',
  email: '',
  password: '',
  role: 'EMPLOYEE',
  departmentId: '',
  jobTitle: '',
  phone: '',
  active: true,
};

const EMPTY_DEPT = { name: '', code: '', description: '' };

export function UsersPage({ onToast }) {
  const { isAdmin } = useAuth();
  const [tab, setTab] = useState('users');
  const [users, setUsers] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);

  const [editingUser, setEditingUser] = useState(null);
  const [userForm, setUserForm] = useState(EMPTY_USER);
  const [editingDept, setEditingDept] = useState(null);
  const [deptForm, setDeptForm] = useState(EMPTY_DEPT);
  const [saving, setSaving] = useState(false);

  const loadAll = async (s = search, r = roleFilter) => {
    setLoading(true);
    try {
      const [uRes, dRes] = await Promise.all([
        api.get('/users', { search: s, role: r }),
        api.get('/departments'),
      ]);
      setUsers(uRes.data || []);
      setDepartments(dRes.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAll();
  }, []);

  const handleSaveUser = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        ...userForm,
        departmentId: userForm.departmentId ? Number(userForm.departmentId) : null,
      };
      if (editingUser === 'new') {
        await api.post('/users', payload);
        onToast('User account created', 'success');
      } else {
        if (!payload.password) delete payload.password;
        await api.put(`/users/${editingUser.id}`, payload);
        onToast('User updated', 'success');
      }
      setEditingUser(null);
      loadAll();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteUser = async (u) => {
    if (!window.confirm(`Delete user ${u.email}?`)) return;
    try {
      await api.delete(`/users/${u.id}`);
      onToast('User deleted', 'success');
      loadAll();
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  const handleSaveDept = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (editingDept === 'new') {
        await api.post('/departments', deptForm);
        onToast('Department created', 'success');
      } else {
        await api.put(`/departments/${editingDept.id}`, deptForm);
        onToast('Department updated', 'success');
      }
      setEditingDept(null);
      loadAll();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteDept = async (d) => {
    if (!window.confirm(`Delete department ${d.name}?`)) return;
    try {
      await api.delete(`/departments/${d.id}`);
      onToast('Department deleted', 'success');
      loadAll();
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  return (
    <div>
      <div className="tabs">
        <button type="button" className={`tab-btn ${tab === 'users' ? 'active' : ''}`} onClick={() => setTab('users')}>
          Users ({users.length})
        </button>
        <button type="button" className={`tab-btn ${tab === 'departments' ? 'active' : ''}`} onClick={() => setTab('departments')}>
          Departments ({departments.length})
        </button>
      </div>

      {tab === 'users' ? (
        <>
          <div className="toolbar">
            <form
              className="filters-row"
              style={{ flex: 1 }}
              onSubmit={(e) => { e.preventDefault(); loadAll(search, roleFilter); }}
            >
              <div className="search-box">
                <Icons.Search />
                <input
                  className="input"
                  placeholder="Search name, email, title..."
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                />
              </div>
              <select
                className="select inline"
                value={roleFilter}
                onChange={(e) => {
                  setRoleFilter(e.target.value);
                  loadAll(search, e.target.value);
                }}
              >
                <option value="ALL">All Roles</option>
                <option value="ADMIN">Admin</option>
                <option value="TECHNICIAN">Technician</option>
                <option value="EMPLOYEE">Employee</option>
              </select>
              <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
            </form>

            {isAdmin && (
              <button type="button" className="btn btn-primary" onClick={() => { setUserForm(EMPTY_USER); setEditingUser('new'); }}>
                <Icons.Plus /> Add User
              </button>
            )}
          </div>

          <div className="card">
            <div className="table-wrap">
              {loading ? (
                <div className="spinner-center"><div className="spinner" /> Loading directory...</div>
              ) : (
                <table className="table">
                  <thead>
                    <tr>
                      <th>User</th>
                      <th>Role</th>
                      <th>Department</th>
                      <th>Status</th>
                      <th>Last Login</th>
                      {isAdmin && <th>Actions</th>}
                    </tr>
                  </thead>
                  <tbody>
                    {users.map((u) => (
                      <tr key={u.id}>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                            <div className="avatar sm">{getInitials(u.fullName)}</div>
                            <div>
                              <div className="cell-title">{u.fullName}</div>
                              <div className="cell-sub">{u.email}{u.jobTitle ? ` · ${u.jobTitle}` : ''}</div>
                            </div>
                          </div>
                        </td>
                        <td><StatusBadge value={u.role} /></td>
                        <td>{u.departmentName || '—'}</td>
                        <td>
                          <span className={`badge ${u.active ? 'green' : 'red'}`}>
                            {u.active ? 'Active' : 'Inactive'}
                          </span>
                        </td>
                        <td style={{ fontSize: 12.5, whiteSpace: 'nowrap' }}>{formatDateTime(u.lastLoginAt)}</td>
                        {isAdmin && (
                          <td>
                            <div className="actions-cell">
                              <button
                                type="button"
                                className="btn btn-ghost btn-sm"
                                onClick={() => {
                                  setUserForm({
                                    fullName: u.fullName,
                                    email: u.email,
                                    password: '',
                                    role: u.role,
                                    departmentId: u.departmentId || '',
                                    jobTitle: u.jobTitle || '',
                                    phone: u.phone || '',
                                    active: u.active,
                                  });
                                  setEditingUser(u);
                                }}
                              >
                                <Icons.Edit />
                              </button>
                              <button
                                type="button"
                                className="btn btn-ghost btn-sm"
                                style={{ color: 'var(--danger)' }}
                                onClick={() => handleDeleteUser(u)}
                              >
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
        </>
      ) : (
        <>
          <div className="toolbar">
            <span style={{ color: 'var(--text-secondary)', fontSize: 13.5 }}>
              Departments used for ticket routing, asset ownership, and reporting.
            </span>
            {isAdmin && (
              <button type="button" className="btn btn-primary" onClick={() => { setDeptForm(EMPTY_DEPT); setEditingDept('new'); }}>
                <Icons.Plus /> Add Department
              </button>
            )}
          </div>
          <div className="grid-3">
            {departments.map((d) => (
              <div key={d.id} className="card">
                <div className="card-body">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
                    <span className="badge blue mono">{d.code}</span>
                    <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>{d.userCount} users</span>
                  </div>
                  <h3 style={{ margin: '0 0 6px', fontSize: 15 }}>{d.name}</h3>
                  <p style={{ margin: '0 0 12px', fontSize: 13, color: 'var(--text-secondary)' }}>
                    {d.description || 'No description provided.'}
                  </p>
                  {isAdmin && (
                    <div className="actions-cell">
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          setDeptForm({ name: d.name, code: d.code, description: d.description || '' });
                          setEditingDept(d);
                        }}
                      >
                        Edit
                      </button>
                      <button type="button" className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => handleDeleteDept(d)}>
                        Delete
                      </button>
                    </div>
                  )}
                </div>
              </div>
            ))}
          </div>
        </>
      )}

      {editingUser && (
        <Modal
          title={editingUser === 'new' ? 'Create User Account' : `Edit ${editingUser.fullName}`}
          onClose={() => setEditingUser(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditingUser(null)}>Cancel</button>
              <button type="submit" form="user-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save User'}
              </button>
            </>
          }
        >
          <form id="user-form" onSubmit={handleSaveUser}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Full Name *</label>
                <input className="input" required value={userForm.fullName} onChange={(e) => setUserForm({ ...userForm, fullName: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Email *</label>
                <input className="input" type="email" required value={userForm.email} onChange={(e) => setUserForm({ ...userForm, email: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">
                  Password {editingUser === 'new' ? '*' : '(leave blank to keep)'}
                </label>
                <input
                  className="input"
                  type="password"
                  required={editingUser === 'new'}
                  minLength={editingUser === 'new' ? 8 : undefined}
                  value={userForm.password}
                  onChange={(e) => setUserForm({ ...userForm, password: e.target.value })}
                />
              </div>
              <div className="form-group">
                <label className="form-label">Role</label>
                <select className="select" value={userForm.role} onChange={(e) => setUserForm({ ...userForm, role: e.target.value })}>
                  <option value="EMPLOYEE">Employee</option>
                  <option value="TECHNICIAN">Technician</option>
                  <option value="ADMIN">Administrator</option>
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Department</label>
                <select className="select" value={userForm.departmentId} onChange={(e) => setUserForm({ ...userForm, departmentId: e.target.value })}>
                  <option value="">None</option>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Job Title</label>
                <input className="input" value={userForm.jobTitle} onChange={(e) => setUserForm({ ...userForm, jobTitle: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Phone</label>
                <input className="input" value={userForm.phone} onChange={(e) => setUserForm({ ...userForm, phone: e.target.value })} />
              </div>
              <div className="form-group" style={{ justifyContent: 'center' }}>
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: 8, cursor: 'pointer', fontWeight: 600 }}>
                  <input type="checkbox" checked={userForm.active} onChange={(e) => setUserForm({ ...userForm, active: e.target.checked })} />
                  Account Active
                </label>
              </div>
            </div>
          </form>
        </Modal>
      )}

      {editingDept && (
        <Modal
          title={editingDept === 'new' ? 'Create Department' : `Edit ${editingDept.name}`}
          onClose={() => setEditingDept(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditingDept(null)}>Cancel</button>
              <button type="submit" form="dept-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Department'}
              </button>
            </>
          }
        >
          <form id="dept-form" onSubmit={handleSaveDept}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Department Name *</label>
                <input className="input" required value={deptForm.name} onChange={(e) => setDeptForm({ ...deptForm, name: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Code *</label>
                <input className="input mono" required placeholder="IT-OPS" value={deptForm.code} onChange={(e) => setDeptForm({ ...deptForm, code: e.target.value })} />
              </div>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Description</label>
              <textarea className="textarea" rows={3} value={deptForm.description} onChange={(e) => setDeptForm({ ...deptForm, description: e.target.value })} />
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
