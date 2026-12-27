import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { Icons } from '../components/Icons';
import { StatusBadge } from '../components/StatusBadge';
import { formatDateTime } from '../utils/format';

export function NotificationsPage({ onOpenTicket, onUnreadChange, onToast }) {
  const [items, setItems] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [loading, setLoading] = useState(true);

  const load = async (onlyUnread = unreadOnly) => {
    setLoading(true);
    try {
      const res = await api.get('/notifications', { unreadOnly: onlyUnread ? 'true' : 'false', limit: 100 });
      setItems(res.data?.items || []);
      const count = res.data?.unreadCount ?? 0;
      setUnreadCount(count);
      onUnreadChange?.(count);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const markRead = async (n) => {
    try {
      const res = await api.post(`/notifications/${n.id}/read`, {});
      setItems((prev) => prev.map((it) => (it.id === n.id ? { ...it, read: true } : it)));
      const next = res.data?.unreadCount ?? Math.max(0, unreadCount - 1);
      setUnreadCount(next);
      onUnreadChange?.(next);
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  const markAllRead = async () => {
    try {
      await api.post('/notifications/read-all', {});
      setItems((prev) => prev.map((it) => ({ ...it, read: true })));
      setUnreadCount(0);
      onUnreadChange?.(0);
      onToast('All notifications marked as read', 'success');
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  return (
    <div>
      <div className="toolbar">
        <div className="filters-row">
          <button
            type="button"
            className={`btn btn-sm ${!unreadOnly ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => { setUnreadOnly(false); load(false); }}
          >
            All Notifications
          </button>
          <button
            type="button"
            className={`btn btn-sm ${unreadOnly ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => { setUnreadOnly(true); load(true); }}
          >
            Unread ({unreadCount})
          </button>
        </div>

        <div className="filters-row">
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => load()}>
            <Icons.Refresh /> Refresh
          </button>
          {unreadCount > 0 && (
            <button type="button" className="btn btn-primary btn-sm" onClick={markAllRead}>
              <Icons.CheckCircle /> Mark All Read
            </button>
          )}
        </div>
      </div>

      <div className="card">
        {loading ? (
          <div className="spinner-center"><div className="spinner" /> Loading notifications...</div>
        ) : items.length === 0 ? (
          <div className="empty-state">
            <h3>You&apos;re all caught up</h3>
            <p>Ticket creations, assignments, status updates, and resolutions appear here.</p>
          </div>
        ) : (
          <div>
            {items.map((n) => (
              <div key={n.id} className={`notif-item ${n.read ? '' : 'unread'}`}>
                <div style={{ flex: 1 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 4, flexWrap: 'wrap' }}>
                    <StatusBadge value={n.type} />
                    <strong style={{ fontSize: 13.5 }}>{n.title}</strong>
                    {!n.read && <span className="badge blue">New</span>}
                  </div>
                  <div style={{ fontSize: 13, color: 'var(--text-secondary)', marginBottom: 4 }}>
                    {n.message}
                  </div>
                  <div style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
                    {formatDateTime(n.createdAt)}
                  </div>
                </div>
                <div className="actions-cell">
                  {n.ticketId && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        if (!n.read) markRead(n);
                        onOpenTicket(n.ticketId);
                      }}
                    >
                      Open Ticket
                    </button>
                  )}
                  {!n.read && (
                    <button type="button" className="btn btn-ghost btn-sm" onClick={() => markRead(n)}>
                      Mark Read
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
