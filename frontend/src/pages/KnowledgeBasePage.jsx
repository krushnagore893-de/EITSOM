import React, { useEffect, useState } from 'react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Icons } from '../components/Icons';
import { Modal } from '../components/Modal';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, humanize } from '../utils/format';

const KB_CATEGORIES = ['HARDWARE', 'SOFTWARE', 'NETWORK', 'ACCESS', 'EMAIL', 'SECURITY', 'CLOUD', 'POLICY'];
const KB_STATUSES = ['PUBLISHED', 'DRAFT', 'ARCHIVED'];

const EMPTY_FORM = {
  title: '',
  category: 'SOFTWARE',
  summary: '',
  content: '',
  tags: '',
  status: 'PUBLISHED',
};

export function KnowledgeBasePage({ onToast }) {
  const { isStaff, isAdmin } = useAuth();
  const [articles, setArticles] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('ALL');
  const [selected, setSelected] = useState(null);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  const load = async (s = search, c = category) => {
    setLoading(true);
    try {
      const res = await api.get('/kb', { search: s, category: c });
      setArticles(res.data || []);
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  const openArticle = async (id) => {
    try {
      const res = await api.get(`/kb/${id}`);
      setSelected(res.data);
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  const handleHelpful = async (id) => {
    try {
      const res = await api.post(`/kb/${id}/helpful`, {});
      setSelected(res.data);
      onToast('Thanks for your feedback!', 'success');
      load();
    } catch (err) {
      onToast(err.message, 'error');
    }
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (editing === 'new') {
        const res = await api.post('/kb', form);
        onToast(res.message || 'Article published', 'success');
      } else {
        await api.put(`/kb/${editing.id}`, form);
        onToast('Article updated', 'success');
      }
      setEditing(null);
      setSelected(null);
      load();
    } catch (err) {
      onToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (article) => {
    if (!window.confirm(`Delete article ${article.articleCode}?`)) return;
    try {
      await api.delete(`/kb/${article.id}`);
      onToast('Article deleted', 'success');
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
          onSubmit={(e) => { e.preventDefault(); load(search, category); }}
        >
          <div className="search-box">
            <Icons.Search />
            <input
              className="input"
              placeholder="Search guides, errors, tags..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <select
            className="select inline"
            value={category}
            onChange={(e) => {
              setCategory(e.target.value);
              load(search, e.target.value);
            }}
          >
            <option value="ALL">All Categories</option>
            {KB_CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
          </select>
          <button type="submit" className="btn btn-secondary btn-sm">Search</button>
        </form>

        {isStaff && (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => { setForm(EMPTY_FORM); setEditing('new'); }}
          >
            <Icons.Plus /> New Article
          </button>
        )}
      </div>

      {loading ? (
        <div className="spinner-center"><div className="spinner" /> Loading knowledge base...</div>
      ) : articles.length === 0 ? (
        <div className="card">
          <div className="empty-state">
            <h3>No articles found</h3>
            <p>Try a different search keyword or category.</p>
          </div>
        </div>
      ) : (
        <div className="grid-3">
          {articles.map((a) => (
            <div key={a.id} className="kb-card" onClick={() => openArticle(a.id)}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="mono" style={{ fontWeight: 600, color: 'var(--primary)' }}>
                  {a.articleCode}
                </span>
                <div style={{ display: 'flex', gap: 6 }}>
                  <StatusBadge value={a.category} label={humanize(a.category)} />
                  {a.status !== 'PUBLISHED' && <StatusBadge value={a.status} />}
                </div>
              </div>
              <div style={{ fontWeight: 700, fontSize: 15, color: 'var(--text)' }}>{a.title}</div>
              <div style={{ fontSize: 13, color: 'var(--text-secondary)', flex: 1 }}>
                {a.summary || a.content.slice(0, 120) + '...'}
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, color: 'var(--text-muted)', borderTop: '1px solid var(--border)', paddingTop: 10 }}>
                <span>{a.viewsCount} views</span>
                <span>{a.helpfulCount} helpful</span>
              </div>
            </div>
          ))}
        </div>
      )}

      {selected && (
        <Modal
          title={`${selected.articleCode} — ${selected.title}`}
          size="lg"
          onClose={() => setSelected(null)}
          footer={
            <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', flexWrap: 'wrap', gap: 8 }}>
              <div style={{ display: 'flex', gap: 8 }}>
                <button type="button" className="btn btn-success btn-sm" onClick={() => handleHelpful(selected.id)}>
                  <Icons.ThumbUp /> Helpful ({selected.helpfulCount})
                </button>
                {isStaff && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => {
                      setForm({
                        title: selected.title,
                        category: selected.category,
                        summary: selected.summary || '',
                        content: selected.content,
                        tags: selected.tags || '',
                        status: selected.status,
                      });
                      setEditing(selected);
                    }}
                  >
                    <Icons.Edit /> Edit
                  </button>
                )}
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
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 12, alignItems: 'center' }}>
            <StatusBadge value={selected.category} />
            <StatusBadge value={selected.status} />
            <span style={{ fontSize: 12.5, color: 'var(--text-muted)' }}>
              By {selected.authorName} &bull; Updated {formatDate(selected.updatedAt)} &bull; {selected.viewsCount} views
            </span>
          </div>
          {selected.summary && (
            <p style={{ fontSize: 14, fontWeight: 500, color: 'var(--text)', marginTop: 0 }}>
              {selected.summary}
            </p>
          )}
          <div className="kb-content-pre">{selected.content}</div>
          {selected.tags && (
            <div style={{ marginTop: 14, display: 'flex', gap: 6, flexWrap: 'wrap' }}>
              {selected.tags.split(',').map((tag) => (
                <span key={tag.trim()} className="badge gray">#{tag.trim()}</span>
              ))}
            </div>
          )}
        </Modal>
      )}

      {editing && (
        <Modal
          title={editing === 'new' ? 'Create Knowledge Article' : `Edit ${editing.articleCode}`}
          size="lg"
          onClose={() => setEditing(null)}
          footer={
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
              <button type="submit" form="kb-form" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save Article'}
              </button>
            </>
          }
        >
          <form id="kb-form" onSubmit={handleSave}>
            <div className="form-group">
              <label className="form-label">Article Title *</label>
              <input className="input" required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
            </div>
            <div className="form-grid">
              <div className="form-group">
                <label className="form-label">Category</label>
                <select className="select" value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
                  {KB_CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Status</label>
                <select className="select" value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                  {KB_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                </select>
              </div>
            </div>
            <div className="form-group">
              <label className="form-label">Short Summary</label>
              <input className="input" value={form.summary} onChange={(e) => setForm({ ...form, summary: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label">Article Content *</label>
              <textarea className="textarea" required rows={7} value={form.content} onChange={(e) => setForm({ ...form, content: e.target.value })} />
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Tags (comma-separated)</label>
              <input className="input" placeholder="vpn, network, mfa" value={form.tags} onChange={(e) => setForm({ ...form, tags: e.target.value })} />
            </div>
          </form>
        </Modal>
      )}
    </div>
  );
}
