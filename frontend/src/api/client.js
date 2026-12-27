/**
 * JSON API client communicating with EITSOM Java Servlets on Apache Tomcat.
 * Automatically resolves the Tomcat context path when deployed as a WAR
 * (e.g., /Enterprise_IT_Service_Management_System/api/...) and falls back
 * to /api/... during Vite local development.
 */
function resolveApiBase() {
  return '/Enterprise_IT_Service_Management_System/api';
}

const API_BASE = resolveApiBase();

async function request(endpoint, options = {}) {
  const { method = 'GET', body, params } = options;
  let url = `${API_BASE}${endpoint}`;

  if (params) {
    const qs = new URLSearchParams();
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined && value !== null && String(value).trim() !== '') {
        qs.append(key, String(value).trim());
      }
    });
    const str = qs.toString();
    if (str) url += `?${str}`;
  }

  const headers = { Accept: 'application/json' };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  const response = await fetch(url, {
    method,
    headers,
    credentials: 'include',
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  let payload = null;
  try {
    payload = await response.json();
  } catch {
    payload = null;
  }

  if (!response.ok) {
    const message =
      (payload && (payload.error || payload.message)) ||
      `Request failed with status ${response.status}`;
    const err = new Error(message);
    err.status = response.status;
    throw err;
  }

  return payload;
}

export const api = {
  get: (endpoint, params) => request(endpoint, { method: 'GET', params }),
  post: (endpoint, body) => request(endpoint, { method: 'POST', body }),
  put: (endpoint, body) => request(endpoint, { method: 'PUT', body }),
  delete: (endpoint) => request(endpoint, { method: 'DELETE' }),
  health: () =>
    fetch(`${API_BASE}/health`, { credentials: 'include' }).then(async (r) => ({
      ok: r.ok,
      data: await r.json().catch(() => null),
    })),
};
