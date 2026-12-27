
/**
 * JSON API client communicating with EITSOM Java Servlets on Apache Tomcat.
 * Supports Tomcat WAR deployment.
 */

function resolveApiBase() {
  return '/Enterprise_IT_Service_Management_System/api';
}

const API_BASE = resolveApiBase();

/**
 * Build query parameters for GET requests.
 */
function buildQueryParams(params = {}) {
  const query = new URLSearchParams();

  Object.entries(params).forEach(([key, value]) => {
    if (
      value === undefined ||
      value === null ||
      String(value).trim() === '' ||
      String(value).trim().toUpperCase() === 'ALL'
    ) {
      return;
    }

    query.append(key, String(value).trim());
  });

  return query.toString();
}

/**
 * Common API request handler.
 */
async function request(endpoint, options = {}) {
  const {
    method = 'GET',
    body,
    params = {}
  } = options;

  let url = `${API_BASE}${endpoint}`;

  if (method === 'GET') {
    const queryString = buildQueryParams(params);

    if (queryString) {
      url += `?${queryString}`;
    }
  }

  const headers = {
    Accept: 'application/json'
  };

  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  let response;

  try {
    response = await fetch(url, {
      method,
      headers,
      credentials: 'include',
      body: body !== undefined
        ? JSON.stringify(body)
        : undefined
    });
  } catch (error) {
    throw new Error(
      'Unable to connect to EITSOM server. Check Tomcat and MySQL.'
    );
  }

  let payload;

  try {
    payload = await response.json();
  } catch {
    payload = null;
  }

  if (!response.ok) {
    const message =
      payload?.error ||
      payload?.message ||
      `Request failed with status ${response.status}`;

    const error = new Error(message);
    error.status = response.status;

    throw error;
  }

  if (payload === null) {
    throw new Error('Invalid JSON response from server.');
  }

  if (payload.success === false) {
    throw new Error(
      payload.error || payload.message || 'API request failed.'
    );
  }

  return payload;
}

/**
 * Public API methods.
 */
export const api = {
  get: (endpoint, params = {}) =>
    request(endpoint, {
      method: 'GET',
      params
    }),

  post: (endpoint, body) =>
    request(endpoint, {
      method: 'POST',
      body
    }),

  put: (endpoint, body) =>
    request(endpoint, {
      method: 'PUT',
      body
    }),

  delete: (endpoint) =>
    request(endpoint, {
      method: 'DELETE'
    }),

  health: async () => {
    try {
      const response = await fetch(`${API_BASE}/health`, {
        credentials: 'include',
        headers: {
          Accept: 'application/json'
        }
      });

      const data = await response.json().catch(() => null);

      return {
        ok: response.ok,
        data
      };
    } catch (error) {
      return {
        ok: false,
        data: null,
        error: error.message
      };
    }
  }
};
