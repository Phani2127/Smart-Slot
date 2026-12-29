import axios from 'axios';

const API_BASE_URL = (import.meta.env.VITE_API_URL || '').replace(/\/+$/, '');

// Callback injected from store setup to keep Redux synced without circular imports
let onAuthRefreshed = null;
let onAuthCleared = null;

export function registerAuthCallbacks({ onRefresh, onClear }) {
  onAuthRefreshed = onRefresh;
  onAuthCleared = onClear;
}

// withCredentials: true ensures the browser sends & stores HttpOnly auth cookies
const axiosInstance = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 20000,
});

// Separate client without interceptors to avoid infinite 401 refresh loops
const refreshClient = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

let isRefreshing = false;
let failedQueue = [];

function processQueue(error) {
  failedQueue.forEach(({ resolve, reject }) => {
    if (error) {
      reject(error);
    } else {
      resolve();
    }
  });
  failedQueue = [];
}

const SKIP_REFRESH_PATHS = [
  '/api/auth/login',
  '/api/auth/register',
  '/api/auth/refresh',
  '/api/auth/logout',
  '/api/auth/forgot-password',
  '/api/auth/reset-password',
];

axiosInstance.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const status = error.response?.status;
    const reqUrl = originalRequest?.url || '';

    const shouldSkip = SKIP_REFRESH_PATHS.some((path) => reqUrl.includes(path));
    if (status !== 401 || !originalRequest || originalRequest._retry || shouldSkip) {
      return Promise.reject(error);
    }

    if (isRefreshing) {
      return new Promise((resolve, reject) => {
        failedQueue.push({ resolve, reject });
      })
        .then(() => axiosInstance(originalRequest))
        .catch((queueErr) => Promise.reject(queueErr));
    }

    originalRequest._retry = true;
    isRefreshing = true;

    try {
      // Browser automatically attaches the HttpOnly smartslot_refresh_token cookie
      const { data } = await refreshClient.post('/api/auth/refresh');
      if (onAuthRefreshed) onAuthRefreshed(data);
      processQueue(null);
      return axiosInstance(originalRequest);
    } catch (refreshError) {
      processQueue(refreshError);
      if (onAuthCleared) onAuthCleared();
      return Promise.reject(refreshError);
    } finally {
      isRefreshing = false;
    }
  }
);

export function resolveAssetUrl(url) {
  if (!url) return null;
  if (/^https?:\/\//i.test(url) || url.startsWith('data:')) return url;
  if (API_BASE_URL) return `${API_BASE_URL}${url.startsWith('/') ? '' : '/'}${url}`;
  return url;
}

export default axiosInstance;
