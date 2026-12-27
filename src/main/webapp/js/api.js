/**
 * Shared JSON API client and formatting/UI helpers for EITSOM Java Servlets.
 */
(function (window) {
  function resolveBasePath() {
    var path = window.location.pathname || '/';
    var idx = path.lastIndexOf('/');
    var dir = idx >= 0 ? path.substring(0, idx) : '';
    return dir;
  }

  var BASE_PATH = resolveBasePath();
  var API_BASE = BASE_PATH + '/api';

  async function request(endpoint, options) {
    options = options || {};
    var method = options.method || 'GET';
    var url = API_BASE + endpoint;

    if (options.params) {
      var qs = new URLSearchParams();
      Object.keys(options.params).forEach(function (k) {
        var v = options.params[k];
        if (v !== undefined && v !== null && String(v).trim() !== '') {
          qs.append(k, String(v).trim());
        }
      });
      var str = qs.toString();
      if (str) url += '?' + str;
    }

    var headers = { Accept: 'application/json' };
    if (options.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }

    var response = await fetch(url, {
      method: method,
      headers: headers,
      credentials: 'include',
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });

    var payload = null;
    try {
      payload = await response.json();
    } catch (e) {
      payload = null;
    }

    if (!response.ok) {
      var msg =
        (payload && (payload.error || payload.message)) ||
        'Request failed with status ' + response.status;
      var err = new Error(msg);
      err.status = response.status;
      throw err;
    }
    return payload;
  }

  function esc(str) {
    if (str === null || str === undefined) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function humanize(str) {
    if (!str) return '—';
    return String(str)
      .toLowerCase()
      .split('_')
      .map(function (w) { return w ? w.charAt(0).toUpperCase() + w.slice(1) : ''; })
      .join(' ');
  }

  function formatDateTime(value) {
    if (!value) return '—';
    var d = new Date(value);
    if (Number.isNaN(d.getTime())) return String(value);
    return d.toLocaleString('en-IN', {
      day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
    });
  }

  function formatDate(value) {
    if (!value) return '—';
    var d = new Date(value);
    if (Number.isNaN(d.getTime())) return String(value);
    return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  function formatCurrency(amount) {
    return new Intl.NumberFormat('en-US', {
      style: 'currency', currency: 'USD', maximumFractionDigits: 0,
    }).format(Number(amount || 0));
  }

  function getInitials(name) {
    if (!name) return 'U';
    return String(name).trim().split(/\s+/).slice(0, 2)
      .map(function (p) { return p[0] ? p[0].toUpperCase() : ''; }).join('');
  }

  var BADGE_TONES = {
    OPEN: 'blue', IN_PROGRESS: 'sky', PENDING: 'amber', RESOLVED: 'green', CLOSED: 'gray',
    CRITICAL: 'red', HIGH: 'amber', MEDIUM: 'blue', LOW: 'gray',
    ASSIGNED: 'blue', IN_STOCK: 'green', MAINTENANCE: 'amber', RETIRED: 'gray',
    ACTIVE: 'green', RETURNED: 'gray', ON_LEAVE: 'amber', TERMINATED: 'red',
    AVAILABLE: 'green', BUSY: 'amber', OFFLINE: 'gray',
    DRAFT: 'gray', PENDING_APPROVAL: 'amber', APPROVED: 'green', REJECTED: 'red',
    IMPLEMENTED: 'purple', ROLLED_BACK: 'red',
    ADMIN: 'purple', TECHNICIAN: 'blue', EMPLOYEE: 'gray',
    PUBLISHED: 'green', ARCHIVED: 'gray',
    INCIDENT: 'red', SERVICE_REQUEST: 'sky', PROBLEM: 'purple',
    TICKET_CREATED: 'blue', TICKET_ASSIGNED: 'sky', TICKET_STATUS_UPDATED: 'amber',
    TICKET_RESOLVED: 'green', ASSET_ASSIGNED: 'purple', SYSTEM: 'gray',
  };

  function badge(value, label) {
    var key = String(value || '').toUpperCase();
    var tone = BADGE_TONES[key] || 'gray';
    return '<span class="badge ' + tone + '">' + esc(label || humanize(value)) + '</span>';
  }

  function toast(message, type) {
    var stack = document.getElementById('toast-stack');
    if (!stack) {
      stack = document.createElement('div');
      stack.id = 'toast-stack';
      stack.className = 'toast-stack';
      document.body.appendChild(stack);
    }
    var el = document.createElement('div');
    el.className = 'toast ' + (type || 'info');
    el.textContent = message;
    stack.appendChild(el);
    setTimeout(function () {
      if (el.parentNode) el.parentNode.removeChild(el);
    }, 3600);
  }

  function showModal(options) {
    closeModal();
    var backdrop = document.createElement('div');
    backdrop.id = 'eitsom-modal';
    backdrop.className = 'modal-backdrop';
    backdrop.innerHTML =
      '<div class="modal ' + (options.size === 'lg' ? 'lg' : '') + '" role="dialog" aria-modal="true">' +
        '<div class="modal-header">' +
          '<h2>' + esc(options.title || '') + '</h2>' +
          '<button type="button" class="btn btn-ghost" data-modal-close aria-label="Close">&times;</button>' +
        '</div>' +
        '<div class="modal-body">' + (options.body || '') + '</div>' +
        (options.footer ? '<div class="modal-footer">' + options.footer + '</div>' : '') +
      '</div>';

    backdrop.addEventListener('mousedown', function (e) {
      if (e.target === backdrop) closeModal();
    });
    backdrop.querySelectorAll('[data-modal-close]').forEach(function (btn) {
      btn.addEventListener('click', closeModal);
    });
    document.body.appendChild(backdrop);
    return backdrop;
  }

  function closeModal() {
    var el = document.getElementById('eitsom-modal');
    if (el && el.parentNode) el.parentNode.removeChild(el);
  }

  function renderBars(containerId, items, emptyText) {
    var el = document.getElementById(containerId);
    if (!el) return;
    if (!items || !items.length) {
      el.innerHTML = '<p style="color:var(--text-muted);font-size:13px;">' + esc(emptyText || 'No data yet.') + '</p>';
      return;
    }
    var colors = {
      OPEN: '#2563eb', IN_PROGRESS: '#0284c7', PENDING: '#d97706', RESOLVED: '#059669', CLOSED: '#64748b',
      CRITICAL: '#dc2626', HIGH: '#ea580c', MEDIUM: '#2563eb', LOW: '#64748b',
    };
    var palette = ['#2563eb', '#0284c7', '#7c3aed', '#059669', '#d97706', '#dc2626', '#475569'];
    var max = Math.max.apply(null, items.map(function (i) { return i.count || 0; }).concat([1]));
    el.innerHTML = items.map(function (item, idx) {
      var pct = Math.round(((item.count || 0) / max) * 100);
      var color = colors[item.label] || palette[idx % palette.length];
      return '<div class="bar-row">' +
        '<div class="bar-label" title="' + esc(humanize(item.label)) + '">' + esc(humanize(item.label)) + '</div>' +
        '<div class="bar-track"><div class="bar-fill" style="width:' + pct + '%;background:' + color + ';"></div></div>' +
        '<div class="bar-count">' + esc(item.count) + '</div>' +
      '</div>';
    }).join('');
  }

  function renderSlaRing(percent, size) {
    size = size || 136;
    var clamped = Math.max(0, Math.min(100, Number(percent) || 0));
    var stroke = 13;
    var radius = (size - stroke) / 2;
    var circ = 2 * Math.PI * radius;
    var offset = circ - (clamped / 100) * circ;
    var color = clamped >= 90 ? '#059669' : clamped >= 75 ? '#d97706' : '#dc2626';
    return '<svg width="' + size + '" height="' + size + '" viewBox="0 0 ' + size + ' ' + size + '">' +
      '<circle cx="' + (size / 2) + '" cy="' + (size / 2) + '" r="' + radius + '" fill="none" stroke="#e2e8f0" stroke-width="' + stroke + '"/>' +
      '<circle cx="' + (size / 2) + '" cy="' + (size / 2) + '" r="' + radius + '" fill="none" stroke="' + color + '" stroke-width="' + stroke + '" stroke-linecap="round" stroke-dasharray="' + circ + '" stroke-dashoffset="' + offset + '" transform="rotate(-90 ' + (size / 2) + ' ' + (size / 2) + ')"/>' +
      '<text x="50%" y="49%" dominant-baseline="middle" text-anchor="middle" font-size="24" font-weight="800" fill="#0f172a">' + clamped.toFixed(0) + '%</text>' +
      '<text x="50%" y="65%" dominant-baseline="middle" text-anchor="middle" font-size="10.5" font-weight="600" fill="#64748b">SLA MET</text>' +
    '</svg>';
  }

  function exportCsv(filename, headers, rows) {
    function csvEsc(v) { return '"' + String(v == null ? '' : v).replace(/"/g, '""') + '"'; }
    var csv = [headers.map(csvEsc).join(',')]
      .concat(rows.map(function (r) { return r.map(csvEsc).join(','); }))
      .join('\n');
    var blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    var url = URL.createObjectURL(blob);
    var a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  }

  function getParam(name) {
    return new URLSearchParams(window.location.search).get(name);
  }

  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape') closeModal();
  });

  window.EITSOM = {
    basePath: BASE_PATH,
    api: {
      get: function (ep, params) { return request(ep, { method: 'GET', params: params }); },
      post: function (ep, body) { return request(ep, { method: 'POST', body: body }); },
      put: function (ep, body) { return request(ep, { method: 'PUT', body: body }); },
      del: function (ep) { return request(ep, { method: 'DELETE' }); },
      health: function () {
        return fetch(API_BASE + '/health', { credentials: 'include' })
          .then(function (r) { return { ok: r.ok }; })
          .catch(function () { return { ok: false }; });
      },
    },
    esc: esc,
    humanize: humanize,
    formatDateTime: formatDateTime,
    formatDate: formatDate,
    formatCurrency: formatCurrency,
    getInitials: getInitials,
    badge: badge,
    toast: toast,
    showModal: showModal,
    closeModal: closeModal,
    renderBars: renderBars,
    renderSlaRing: renderSlaRing,
    exportCsv: exportCsv,
    getParam: getParam,
  };
})(window);
