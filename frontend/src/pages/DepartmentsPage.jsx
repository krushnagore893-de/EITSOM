import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';

const EMPTY_DEPT = { name: '', code: '', description: '', managerUserId: '' };

export function DepartmentsPage({ onToast }) {
  const { isAdmin } = useAuth();
  const [departments, setDepartments] = useState([]);
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_DEPT);
  const [saving, setSaving] = useState(false);

  const load = async () => {
    setLoading(true);
    try {
      const [dRes, uRes] = await Promise.all([
        api.get('/departments'),
        api.get('/users').catch(() => ({ data: [] })),
      ]);
      setDepartments(dRes.data || []);
      setUsers(uRes.data || []);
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
        managerUserId: form.managerUserId ? Number(form.managerUserId) : null,
      };
      if (editing === 'new') {
        await api.post('/departments', payload);
        onToast('Department created', 'success');
      } else {
        await api.put(`/departments/${editing.id}`, payload);
        onToast('Department updated', 'success');
      }
      setEditing(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (d) => {
    if (!window.confirm(`Delete department ${d.name}?`)) return;
    try {
      await api.delete(`/departments/${d.id}`);
      onToast(`Deleted ${d.name}`, 'success');
      load();
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  return (
    <div>
      <div className="toolbar">
        <span style={{ color: 'var(--text-secondary)', fontSize: 13.5 }}>
          Manage enterprise departments, ownership, and headcount / asset / ticket totals.
        </span>
        {isAdmin && (
          <button type="button" className="btn btn-primary" onClick={() => { setForm(EMPTY_DEPT); setEditing('new'); }}>
            <Icons.Plus /> Add Department
          </button>
        )}
      </div>

      {loading ? (
        <div className="spinner-center"><div className="spinner" /> Loading departments...</div>
      ) : (
        <div className="grid-3">
          {departments.map((d) => (
            <div key={d.id} className="card">
              <div className="card-body">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
                  <span className="badge blue mono">{d.code}</span>
                  <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                    {d.managerName ? `Lead: ${d.managerName}` : 'No lead assigned'}
                  </span>
                </div>
                <h3 style={{ margin: '0 0 6px', fontSize: 16 }}>{d.name}</h3>
                <p style={{ margin: '0 0 14px', fontSize: 13, color: 'var(--text-secondary)', minHeight: 38 }}>
                  {d.description || 'No description provided.'}
                </p>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 8, padding: '10px 0', borderTop: '1px solid var(--border)', borderBottom: '1px solid var(--border)', marginBottom: 12, textAlign: 'center' }}>
                  <div><div style={{ fontWeight: 800, fontSize: 16 }}>{d.userCount ?? 0}</div><div style={{ fontSize: 11, color: 'var(--text-muted)' }}>Users</div></div>
                  <div><div style={{ fontWeight: 800, fontSize: 16 }}>{d.assetCount ?? 0}</div><div style={{ fontSize: 11, color: 'var(--text-muted)' }}>Assets</div></div>
                  <div><div style={{ fontWeight: 800, fontSize: 16 }}>{d.ticketCount ?? 0}</div><div style={{ fontSize: 11, color: 'var(--text-muted)' }}>Tickets</div></div>
                </div>
                {isAdmin && (
                  <div className="actions-cell">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        setForm({
                          name: d.name || '',
                          code: d.code || '',
                          description: d.description || '',
                          managerUserId: d.managerUserId || '',
                        });
                        setEditing(d);
                      }}
                    >
                      <Icons.Edit /> Edit
                    </button>
                    <button type="button" className="btn btn-ghost btn-sm" style={{ color: 'var(--danger)' }} onClick={() => handleDelete(d)}>
                      <Icons.Trash /> Delete
                    </button>
                  </div>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {editing && (
        <Modal
          title={editing === 'new' ? 'Create Department' : `Edit ${editing.name}`}
          onClose={() => setEditing(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
              <button type="submit" form="dept-page-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Department'}
              </button>
            </>
          }
        >
          <form id="dept-page-form" onSubmit={handleSave}>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Department Name *</label>
                <input className="input" required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
              </div>
              <div className="form-group">
                <label className="form-label">Code *</label>
                <input className="input mono" required placeholder="IT-OPS" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} />
              </div>
              <div className="form-group full">
                <label className="form-label">Department Manager</label>
                <select className="select" value={form.managerUserId} onChange={(e) => setForm({ ...form, managerUserId: e.target.value })}>
                  <option value="">None</option>
                  {users.map((u) => <option key={u.id} value={u.id}>{u.fullName} ({u.email})</option>)}
                </select>
              </div>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Description</label>
              <textarea className="textarea" rows={3} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
