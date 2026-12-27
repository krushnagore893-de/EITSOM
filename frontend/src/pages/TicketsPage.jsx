import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { formatDateTime, humanize } from '../utils/format';

const CATEGORIES = ['HARDWARE', 'SOFTWARE', 'NETWORK', 'ACCESS', 'EMAIL', 'SECURITY', 'CLOUD', 'OTHER'];
const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
const TYPES = ['INCIDENT', 'SERVICE_REQUEST', 'PROBLEM'];
const STATUSES = ['OPEN', 'IN_PROGRESS', 'PENDING', 'RESOLVED', 'CLOSED'];

export function TicketsPage({
  initialCreate = false,
  initialTicketId = null,
  initialAssigneeId = null,
  onClearIntent,
  onNotifyChange,
  onToast,
}) {
  const { isAdmin, isStaff } = useAuth();
  const [tickets, setTickets] = useState([]);
  const [agents, setAgents] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [loading, setLoading] = useState(true);

  const [filters, setFilters] = useState({
    search: '',
    status: 'ALL',
    priority: 'ALL',
    category: 'ALL',
    type: 'ALL',
    assigneeId: 'ALL',
  });

  const [showCreate, setShowCreate] = useState(false);
  const [createForm, setCreateForm] = useState({
    title: '',
    description: '',
    type: 'INCIDENT',
    category: 'SOFTWARE',
    priority: 'MEDIUM',
    assigneeId: '',
    departmentId: '',
  });
  const [saving, setSaving] = useState(false);

  const [selectedTicket, setSelectedTicket] = useState(null);
  const [editState, setEditState] = useState(null);
  const [commentText, setCommentText] = useState('');
  const [isInternalNote, setIsInternalNote] = useState(false);

  const loadTickets = async (activeFilters = filters) => {
    setLoading(true);
    try {
      const res = await api.get('/tickets', activeFilters);
      setTickets(res.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadTickets();
    api.get('/departments').then((r) => setDepartments(r.data || [])).catch(() => {});
    if (isStaff) {
      api.get('/users/agents').then((r) => setAgents(r.data || [])).catch(() => {});
    }
  }, [isStaff]);

  useEffect(() => {
    if (initialCreate) {
      setShowCreate(true);
      onClearIntent?.();
    } else if (initialTicketId) {
      openDetail(initialTicketId);
      onClearIntent?.();
    } else if (initialAssigneeId) {
      const next = { ...filters, assigneeId: initialAssigneeId };
      setFilters(next);
      loadTickets(next);
      onClearIntent?.();
    }
  }, [initialCreate, initialTicketId, initialAssigneeId]);

  const applyFilter = (key, value) => {
    const next = { ...filters, [key]: value };
    setFilters(next);
    if (key !== 'search') {
      loadTickets(next);
    }
  };

  const openDetail = async (id) => {
    try {
      const res = await api.get(`/tickets/${id}`);
      setSelectedTicket(res.data);
      setEditState({
        status: res.data.status,
        priority: res.data.priority,
        assigneeId: res.data.assigneeId || '',
        resolutionSummary: res.data.resolutionSummary || '',
      });
      setCommentText('');
      setIsInternalNote(false);
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  const handleCreate = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        ...createForm,
        assigneeId: createForm.assigneeId ? Number(createForm.assigneeId) : null,
        departmentId: createForm.departmentId ? Number(createForm.departmentId) : null,
      };
      const res = await api.post('/tickets', payload);
      onToast(res.message || 'Ticket created', 'success');
      setShowCreate(false);
      setCreateForm({
        title: '',
        description: '',
        type: 'INCIDENT',
        category: 'SOFTWARE',
        priority: 'MEDIUM',
        assigneeId: '',
        departmentId: '',
      });
      onNotifyChange?.();
      loadTickets();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleUpdateTicket = async () => {
    if (!selectedTicket || !editState) return;
    setSaving(true);
    try {
      const res = await api.put(`/tickets/${selectedTicket.id}`, {
        status: editState.status,
        priority: editState.priority,
        assigneeId: editState.assigneeId ? Number(editState.assigneeId) : null,
        resolutionSummary: editState.resolutionSummary,
      });
      setSelectedTicket({ ...res.data, comments: selectedTicket.comments });
      onToast(`Updated ${res.data.ticketNumber}`, 'success');
      onNotifyChange?.();
      loadTickets();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleAddComment = async (e) => {
    e.preventDefault();
    if (!commentText.trim() || !selectedTicket) return;
    setSaving(true);
    try {
      const res = await api.post(`/tickets/${selectedTicket.id}/comments`, {
        body: commentText,
        internal: isInternalNote,
      });
      setSelectedTicket((prev) => ({
        ...prev,
        comments: [...(prev.comments || []), res.data],
      }));
      setCommentText('');
      onToast(isInternalNote ? 'Internal note added' : 'Reply posted', 'success');
      loadTickets();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (ticket) => {
    if (!window.confirm(`Permanently delete ticket ${ticket.ticketNumber}?`)) return;
    try {
      await api.delete(`/tickets/${ticket.id}`);
      onToast(`Deleted ${ticket.ticketNumber}`, 'success');
      setSelectedTicket(null);
      loadTickets();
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
          onSubmit={(e) => {
            e.preventDefault();
            loadTickets(filters);
          }}
        >
          <div className="search-box">
            <Icons.Search />
            <input
              className="input"
              placeholder="Search ID, title, requester..."
              value={filters.search}
              onChange={(e) => applyFilter('search', e.target.value)}
            />
          </div>
          <select
            className="select inline"
            value={filters.status}
            onChange={(e) => applyFilter('status', e.target.value)}
          >
            <option value="ALL">All Statuses</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>{humanize(s)}</option>
            ))}
          </select>
          <select
            className="select inline"
            value={filters.priority}
            onChange={(e) => applyFilter('priority', e.target.value)}
          >
            <option value="ALL">All Priorities</option>
            {PRIORITIES.map((p) => (
              <option key={p} value={p}>{humanize(p)}</option>
            ))}
          </select>
          <select
            className="select inline"
            value={filters.category}
            onChange={(e) => applyFilter('category', e.target.value)}
          >
            <option value="ALL">All Categories</option>
            {CATEGORIES.map((c) => (
              <option key={c} value={c}>{humanize(c)}</option>
            ))}
          </select>
          {isAdmin && (
            <select
              className="select inline"
              value={filters.assigneeId}
              onChange={(e) => applyFilter('assigneeId', e.target.value)}
            >
              <option value="ALL">All Technicians</option>
              <option value="UNASSIGNED">Unassigned</option>
              {agents.map((a) => (
                <option key={a.id} value={String(a.id)}>{a.fullName}</option>
              ))}
            </select>
          )}
          <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
        </form>

        <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
          <Icons.Plus /> Create Ticket
        </button>
      </div>

      <div className="card">
        <div className="table-wrap">
          {loading ? (
            <div className="spinner-center"><div className="spinner" /> Loading tickets...</div>
          ) : tickets.length === 0 ? (
            <div className="empty-state">
              <h3>No matching tickets</h3>
              <p>Try clearing your filters or create a new IT incident / request.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Ticket #</th>
                  <th>Summary</th>
                  <th>Type</th>
                  <th>Priority</th>
                  <th>Status</th>
                  <th>Assignee</th>
                  <th>SLA Target</th>
                </tr>
              </thead>
              <tbody>
                {tickets.map((t) => (
                  <tr key={t.id} className="clickable" onClick={() => openDetail(t.id)}>
                    <td className="mono" style={{ fontWeight: 600, color: 'var(--primary)' }}>
                      {t.ticketNumber}
                    </td>
                    <td>
                      <div className="cell-title">{t.title}</div>
                      <div className="cell-sub">
                        {humanize(t.category)} &bull; {t.requesterName} &bull; {t.commentCount} comments
                      </div>
                    </td>
                    <td><StatusBadge value={t.type} /></td>
                    <td><StatusBadge value={t.priority} /></td>
                    <td><StatusBadge value={t.status} /></td>
                    <td>{t.assigneeName || <span style={{ color: 'var(--text-muted)' }}>Unassigned</span>}</td>
                    <td style={{ whiteSpace: 'nowrap' }}>
                      {t.slaBreached ? (
                        <span className="badge red">Breached</span>
                      ) : (
                        <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
                          {formatDateTime(t.dueAt)}
                        </span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>

      {showCreate && (
        <Modal
          title="Create New IT Ticket"
          onClose={() => setShowCreate(false)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setShowCreate(false)}>
                Cancel
              </button>
              <button type="submit" form="create-ticket-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Submitting...' : 'Submit Ticket'}
              </button>
            </>
          }
        >
          <form id="create-ticket-form" onSubmit={handleCreate}>
            <div className="form-group">
              <label className="form-label">Subject / Title *</label>
              <input
                className="input"
                required
                minLength={4}
                placeholder="e.g., Unable to connect to corporate VPN"
                value={createForm.title}
                onChange={(e) => setCreateForm({ ...createForm, title: e.target.value })}
              />
            </div>

            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Type</label>
                <select
                  className="select"
                  value={createForm.type}
                  onChange={(e) => setCreateForm({ ...createForm, type: e.target.value })}
                >
                  {TYPES.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Category</label>
                <select
                  className="select"
                  value={createForm.category}
                  onChange={(e) => setCreateForm({ ...createForm, category: e.target.value })}
                >
                  {CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Priority (sets SLA timer)</label>
                <select
                  className="select"
                  value={createForm.priority}
                  onChange={(e) => setCreateForm({ ...createForm, priority: e.target.value })}
                >
                  {PRIORITIES.map((p) => <option key={p} value={p}>{humanize(p)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Department</label>
                <select
                  className="select"
                  value={createForm.departmentId}
                  onChange={(e) => setCreateForm({ ...createForm, departmentId: e.target.value })}
                >
                  <option value="">My Department (Default)</option>
                  {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              {isStaff && (
                <div className="form-group full">
                  <label className="form-label">Assign Agent</label>
                  <select
                    className="select"
                    value={createForm.assigneeId}
                    onChange={(e) => setCreateForm({ ...createForm, assigneeId: e.target.value })}
                  >
                    <option value="">Unassigned</option>
                    {agents.map((a) => (
                      <option key={a.id} value={a.id}>{a.fullName} ({humanize(a.role)})</option>
                    ))}
                  </select>
                </div>
              )}
            </div>

            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Detailed Description *</label>
              <textarea
                className="textarea"
                required
                rows={4}
                placeholder="Describe symptoms, error messages, affected users, and any troubleshooting tried..."
                value={createForm.description}
                onChange={(e) => setCreateForm({ ...createForm, description: e.target.value })}
              />
            </div>
          </form>
        </Modal>
      )}

      {selectedTicket && (
        <Modal
          title={`${selectedTicket.ticketNumber} — ${selectedTicket.title}`}
          size="lg"
          onClose={() => setSelectedTicket(null)}
          footer={
            <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%' }}>
              <div>
                {isAdmin && (
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => handleDelete(selectedTicket)}
                  >
                    <Icons.Trash /> Delete Ticket
                  </button>
                )}
              </div>
              <button type="button" className="btn btn-secondary" onClick={() => setSelectedTicket(null)}>
                Close
              </button>
            </div>
          }
        >
          <div className="detail-split">
            <div>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 14 }}>
                <StatusBadge value={selectedTicket.type} />
                <StatusBadge value={selectedTicket.priority} />
                <StatusBadge value={selectedTicket.status} />
                {selectedTicket.slaBreached && <span className="badge red">SLA Breached</span>}
              </div>

              <div className="kb-content-pre" style={{ marginBottom: 18 }}>
                {selectedTicket.description}
              </div>

              {selectedTicket.resolutionSummary && (
                <div className="alert info" style={{ marginBottom: 18 }}>
                  <strong>Resolution Summary:</strong> {selectedTicket.resolutionSummary}
                </div>
              )}

              <h3 style={{ margin: '0 0 8px', fontSize: 14.5 }}>
                Activity &amp; Comments ({selectedTicket.comments?.length || 0})
              </h3>

              <div className="comment-list">
                {(selectedTicket.comments || []).length === 0 ? (
                  <p style={{ color: 'var(--text-muted)', fontSize: 13 }}>No comments yet.</p>
                ) : (
                  selectedTicket.comments.map((c) => (
                    <div key={c.id} className={`comment-card ${c.internal ? 'internal' : ''}`}>
                      <div className="comment-meta">
                        <span>
                          <strong style={{ color: 'var(--text)' }}>{c.authorName}</strong>{' '}
                          <StatusBadge value={c.authorRole} />{' '}
                          {c.internal && <span className="badge amber">Internal Note</span>}
                        </span>
                        <span>{formatDateTime(c.createdAt)}</span>
                      </div>
                      <div className="comment-body">{c.body}</div>
                    </div>
                  ))
                )}
              </div>

              <form onSubmit={handleAddComment} style={{ marginTop: 14 }}>
                <textarea
                  className="textarea"
                  rows={3}
                  placeholder="Write an update or reply..."
                  value={commentText}
                  onChange={(e) => setCommentText(e.target.value)}
                />
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 8 }}>
                  <div>
                    {isStaff && (
                      <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, fontSize: 12.5, cursor: 'pointer' }}>
                        <input
                          type="checkbox"
                          checked={isInternalNote}
                          onChange={(e) => setIsInternalNote(e.target.checked)}
                        />
                        Mark as internal agent note (hidden from employee)
                      </label>
                    )}
                  </div>
                  <button type="submit" className="btn btn-primary btn-sm" disabled={saving || !commentText.trim()}>
                    <Icons.Send /> Post
                  </button>
                </div>
              </form>
            </div>

            <div>
              <div className="meta-box" style={{ marginBottom: 16, fontSize: 13 }}>
                <div style={{ display: 'grid', gap: 8 }}>
                  <div><strong>Requester:</strong> {selectedTicket.requesterName}</div>
                  <div><strong>Email:</strong> {selectedTicket.requesterEmail}</div>
                  <div><strong>Department:</strong> {selectedTicket.departmentName || '—'}</div>
                  <div><strong>Category:</strong> {humanize(selectedTicket.category)}</div>
                  <div><strong>Created:</strong> {formatDateTime(selectedTicket.createdAt)}</div>
                  <div><strong>SLA Due:</strong> {formatDateTime(selectedTicket.dueAt)}</div>
                  {selectedTicket.resolvedAt && (
                    <div><strong>Resolved:</strong> {formatDateTime(selectedTicket.resolvedAt)}</div>
                  )}
                </div>
              </div>

              {isStaff && editState && (
                <div className="meta-box">
                  <div style={{ fontWeight: 700, fontSize: 13.5, marginBottom: 12 }}>
                    Agent Triage Controls
                  </div>
                  <div className="form-group">
                    <label className="form-label">Status</label>
                    <select
                      className="select"
                      value={editState.status}
                      onChange={(e) => setEditState({ ...editState, status: e.target.value })}
                    >
                      {STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label">Priority</label>
                    <select
                      className="select"
                      value={editState.priority}
                      onChange={(e) => setEditState({ ...editState, priority: e.target.value })}
                    >
                      {PRIORITIES.map((p) => <option key={p} value={p}>{humanize(p)}</option>)}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label">Assignee</label>
                    <select
                      className="select"
                      value={editState.assigneeId}
                      onChange={(e) => setEditState({ ...editState, assigneeId: e.target.value })}
                    >
                      <option value="">Unassigned</option>
                      {agents.map((a) => (
                        <option key={a.id} value={a.id}>{a.fullName}</option>
                      ))}
                    </select>
                  </div>
                  <div className="form-group">
                    <label className="form-label">Resolution Summary</label>
                    <textarea
                      className="textarea"
                      rows={3}
                      placeholder="Document root cause and fix..."
                      value={editState.resolutionSummary}
                      onChange={(e) => setEditState({ ...editState, resolutionSummary: e.target.value })}
                    />
                  </div>
                  <button
                    type="button"
                    className="btn btn-primary"
                    style={{ width: '100%' }}
                    onClick={handleUpdateTicket}
                    disabled={saving}
                  >
                    {saving ? 'Saving...' : 'Save Changes'}
                  </button>
                </div>
              )}
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
