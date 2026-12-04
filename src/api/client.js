
const BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';

const TOKEN_KEY = 'emp_token';
const REFRESH_TOKEN_KEY = 'emp_refresh_token';
const USER_KEY = 'emp_user';

const authStorage = () => window.sessionStorage;

export class ApiError extends Error {
  constructor(message, code, status, data) {
    super(message || '请求失败');
    this.name = 'ApiError';
    this.code = code;
    this.status = status;
    this.data = data;
  }
}

let unauthorizedHandler = null;

let sessionExpiredNotified = false;

export const setUnauthorizedHandler = (handler) => {
  unauthorizedHandler = handler;
};

export const getToken = () => {
  try {
    return authStorage().getItem(TOKEN_KEY) || '';
  } catch {
    return '';
  }
};

export const setToken = (token) => {
  try {
    if (token) {
      authStorage().setItem(TOKEN_KEY, token);
      sessionExpiredNotified = false;
      // 换到新会话（含首次登录）时清掉上一次的续期结果，否则会一直复用旧的 false。
      refreshPromise = null;
    } else {
      authStorage().removeItem(TOKEN_KEY);
    }
  } catch {

  }
};

export const getRefreshToken = () => {
  try {
    return authStorage().getItem(REFRESH_TOKEN_KEY) || '';
  } catch {
    return '';
  }
};

export const setRefreshToken = (token) => {
  try {
    if (token) authStorage().setItem(REFRESH_TOKEN_KEY, token);
    else authStorage().removeItem(REFRESH_TOKEN_KEY);
  } catch {

  }
};

export const getStoredUser = () => {
  try {
    const raw = authStorage().getItem(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
};

export const setStoredUser = (user) => {
  try {
    if (user) authStorage().setItem(USER_KEY, JSON.stringify(user));
    else authStorage().removeItem(USER_KEY);
  } catch {

  }
};

export const clearAuth = () => {
  setToken('');
  setRefreshToken('');
  setStoredUser(null);
};

const buildQuery = (query) => {
  if (!query) return '';
  const params = new URLSearchParams();
  Object.entries(query).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') return;
    if (Array.isArray(value)) {
      value.forEach((item) => params.append(key, item));
    } else {
      params.append(key, value);
    }
  });
  const text = params.toString();
  return text ? `?${text}` : '';
};

const parseBody = async (response) => {
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
};

let refreshPromise = null;

const refreshSession = async () => {
  if (refreshPromise) return refreshPromise;
  // 记下发起续期时的访问令牌：期间如果换人登录（setToken 只清指针，杀不掉已在跑的请求），
  // 旧会话的续期结果必须丢弃，否则会把上一个账号的 token 写进当前会话。
  const tokenAtStart = getToken();
  refreshPromise = (async () => {
    try {
      const refreshToken = getRefreshToken();
      // 没有刷新令牌就直接失败；这一句必须在 try 里面，
      // 否则提前 return 会跳过 finally，refreshPromise 永远是一个已 resolve 的 false，
      // 之后即使登录拿到新的刷新令牌，本标签页的自动续期也彻底失效。
      if (!refreshToken) return false;
      const response = await fetch(`${BASE_URL}/auth/refresh`, {
        method: 'POST',
        headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
      const payload = await parseBody(response);
      const data = payload && typeof payload === 'object' && 'code' in payload
        ? payload.data
        : payload;
      if (!response.ok || !data?.token) return false;
      if (getToken() !== tokenAtStart) return false;
      setToken(data.token);
      setRefreshToken(data.refreshToken || refreshToken);
      return true;
    } catch {
      return false;
    } finally {
      refreshPromise = null;
    }
  })();
  return refreshPromise;
};

export const request = async (path, options = {}) => {
  const {
    method = 'GET',
    query,
    body,
    formData,
    auth = true,
    retryAfterRefresh = false,
    signal,
    headers: extraHeaders = {},
  } = options;

  const headers = { Accept: 'application/json', ...extraHeaders };
  const token = getToken();
  if (auth && token) headers.Authorization = `Bearer ${token}`;

  let payloadBody;
  if (formData) {
    payloadBody = formData;
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payloadBody = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(`${BASE_URL}${path}${buildQuery(query)}`, {
      method,
      headers,
      body: payloadBody,
      signal,
    });
  } catch (error) {
    if (error?.name === 'AbortError') throw error;
    throw new ApiError('无法连接后端服务，请确认服务已启动', -1, 0, null);
  }

  const payload = await parseBody(response);

  if (response.status === 401 && auth && !retryAfterRefresh) {
    const refreshed = await refreshSession();
    if (refreshed) {
      return request(path, { ...options, retryAfterRefresh: true });
    }
  }

  if (response.status === 401 && auth && token) {
    clearAuth();
    if (!sessionExpiredNotified) {
      sessionExpiredNotified = true;
      if (unauthorizedHandler) unauthorizedHandler();
    }
  }

  if (!response.ok) {
    // 后端未匹配到路由时返回的是 Spring 默认 404（无 message），与「数据不存在」区分开，便于排查
    const fallbackMessage = response.status === 404
      ? `接口路径不存在（404）：${path}`
      : `请求失败（${response.status}）`;
    throw new ApiError(
      payload?.message || fallbackMessage,
      payload?.code ?? response.status,
      response.status,
      payload?.data ?? null,
    );
  }

  if (payload && typeof payload === 'object' && 'code' in payload) {
    if (payload.code !== 0) {
      throw new ApiError(payload.message || '请求失败', payload.code, response.status, payload.data);
    }
    return payload.data;
  }

  return payload;
};

export const http = {
  get: (path, query, options = {}) => request(path, { ...options, method: 'GET', query }),
  post: (path, body, options = {}) => request(path, { ...options, method: 'POST', body }),
  put: (path, body, options = {}) => request(path, { ...options, method: 'PUT', body }),
  patch: (path, body, options = {}) => request(path, { ...options, method: 'PATCH', body }),
  delete: (path, options = {}) => request(path, { ...options, method: 'DELETE' }),
  upload: (path, formData, options = {}) =>
    request(path, { ...options, method: 'POST', formData }),
};
