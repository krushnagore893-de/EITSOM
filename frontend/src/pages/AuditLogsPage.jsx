import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { Icons } from '../components/Icons';
import { formatDateTime } from '../utils/format';

const ENTITIES = ['ALL', 'AUTH', 'TICKET', 'ASSET', 'CHANGE', 'KNOWLEDGE', 'USER', 'DEPARTMENT'];

export function AuditLogsPage({ onToast }) {
  const [logs, setLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [entityType, setEntityType] = useState('ALL');

  const load = async (s = search, e = entityType) => {
    setLoading(true);
    try {
      const res = await api.get('/audit-logs', { search: s, entityType: e, limit: 150 });
      setLogs(res.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  return (
    <div>
      <div className="toolbar">
        <form
          className="filters-row"
          style={{ flex: 1 }}
          onSubmit={(e) => { e.preventDefault(); load(search, entityType); }}
        >
          <div className="search-box">
            <Icons.Search />
            <input
              className="input"
              placeholder="Search actor, action, entity ID, details..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <select
            className="select inline"
            value={entityType}
            onChange={(e) => {
              setEntityType(e.target.value);
              load(search, e.target.value);
            }}
          >
            {ENTITIES.map((ent) => (
              <option key={ent} value={ent}>{ent === 'ALL' ? 'All Modules' : ent}</option>
            ))}
          </select>
          <button type="submit" className="btn btn-secondary btn-sm">Filter</button>
        </form>

        <button type="button" className="btn btn-secondary btn-sm" onClick={() => load()}>
          <Icons.Refresh /> Refresh
        </button>
      </div>

      <div className="card">
        <div className="table-wrap">
          {loading ? (
            <div className="spinner-center"><div className="spinner" /> Loading audit trail...</div>
          ) : logs.length === 0 ? (
            <div className="empty-state">
              <h3>No audit events recorded</h3>
              <p>Security and operational actions appear here automatically.</p>
            </div>
          ) : (
            <table className="table">
              <thead>
                <tr>
                  <th>Timestamp</th>
                  <th>Actor</th>
                  <th>Action</th>
                  <th>Module</th>
                  <th>Entity</th>
                  <th>Details</th>
                  <th>IP Address</th>
                </tr>
              </thead>
              <tbody>
                {logs.map((l) => (
                  <tr key={l.id}>
                    <td style={{ whiteSpace: 'nowrap', fontSize: 12.5 }}>{formatDateTime(l.createdAt)}</td>
                    <td>
                      <div className="cell-title" style={{ fontSize: 13 }}>{l.userName || 'System'}</div>
                      <div className="cell-sub">{l.userEmail || '—'}</div>
                    </td>
                    <td>
                      <span className={`badge mono ${l.action.includes('FAILED') || l.action.includes('DELETED') || l.action.includes('REJECTED') ? 'red' : l.action.includes('APPROVED') || l.action.includes('SUCCESS') ? 'green' : 'blue'}`}>
                        {l.action}
                      </span>
                    </td>
                    <td style={{ fontSize: 12.5, fontWeight: 600 }}>{l.entityType}</td>
                    <td className="mono">{l.entityId || '—'}</td>
                    <td style={{ fontSize: 13, color: 'var(--text-secondary)', maxWidth: 320 }}>{l.details}</td>
                    <td className="mono" style={{ fontSize: 12, color: 'var(--text-muted)' }}>{l.ipAddress || '—'}</td>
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
