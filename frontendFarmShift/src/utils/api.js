// d:\Smart-Farm-Management-System\frontendFarmShift\src\utils\api.js
import axios from 'axios';
import { cachePolicyFor } from '../services/cachePolicy';
import { getAuthToken, clearAuthToken } from './authStorage';
import { dataCache, buildCacheKey, shouldSkipCache } from '../services/dataCache';
import { CLIENT_SESSION_ID } from './clientSession';
import { normalizeApiError, normalizeResponseMessages } from './userMessages';

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api',
  timeout: 30000,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Request interceptor to attach JWT token to every request
api.interceptors.request.use(
  (config) => {
    const token = getAuthToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    const method = config.method?.toLowerCase();
    if (['post', 'put', 'patch', 'delete'].includes(method)) {
      config.headers['X-Client-Id'] = CLIENT_SESSION_ID;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Response interceptor to handle mutations and 401s globally
api.interceptors.response.use(
  (response) => {
    response.data = normalizeResponseMessages(response.data);
    const method = response.config?.method?.toLowerCase();
    const url = String(response.config?.url || '');
    if (
      ['post', 'put', 'patch', 'delete'].includes(method) &&
      !url.includes('/phone-camera/') &&
      !url.includes('/iot/telemetry')
    ) {
      dataCache.invalidateForMutation(url, { source: 'api-mutation' });
    }
    return response;
  },
  (error) => {
    if (error.response?.status === 403 && !String(error.config?.url || '').includes('/role-permissions/me')) window.dispatchEvent(new Event('farmshift:permissions-refresh'));
    if (error.response && error.response.status === 401 && (!error.config?.headers?.Authorization || error.config.headers.Authorization === `Bearer ${getAuthToken()}`)) {
      // Clear token and cache, force re-login if unauthorized
      clearAuthToken();
      dataCache.clearAll();
      // Dispatch event for AuthContext to catch and clear user state
      window.dispatchEvent(new Event('unauthorized'));
    }
    return Promise.reject(normalizeApiError(error));
  }
);

// Helper to guarantee standard AxiosResponse structure
const ensureAxiosResponse = (result, config = {}) => {
  if (result && typeof result === 'object' && 'data' in result && 'status' in result) {
    return result;
  }
  const isApiResponse = result && typeof result === 'object' && 'success' in result && 'data' in result;
  return {
    status: 200,
    statusText: 'OK',
    headers: {},
    config,
    data: isApiResponse ? result : { success: true, data: result }
  };
};

// Wrap api.get with transparent caching & request deduplication
const originalGet = api.get.bind(api);
api.get = (url, config = {}) => {
  if (shouldSkipCache(url, config)) {
    return originalGet(url, config);
  }

  const { signal, forceRefresh, ttl, staleWhileRevalidate = cachePolicyFor(url).staleWhileRevalidate, ...restConfig } = config;
  const cacheKey = buildCacheKey(url, restConfig.params);
  const epoch = dataCache.clearEpoch, scope = dataCache.getUserScope();

  // Decouple background network fetch from caller's AbortSignal so React StrictMode or
  // debounced searches do not abort the background cached promise
  const cachePromise = dataCache
    .fetchWithCache(
      cacheKey,
      () => originalGet(url, restConfig),
      {
        forceRefresh: Boolean(forceRefresh),
        staleWhileRevalidate,
        ttl
      }
    )
    .then((result) => {
      if (epoch !== dataCache.clearEpoch || scope !== dataCache.getUserScope()) throw Object.assign(new Error('canceled'), { name: 'CanceledError', code: 'ERR_CANCELED', __CANCEL__: true });
      const response = ensureAxiosResponse(result, restConfig);
      return { ...response, data: normalizeResponseMessages(response.data) };
    });

  if (!signal) {
    return cachePromise;
  }

  const createCancelError = () => {
    const err = new Error('canceled');
    err.name = 'CanceledError';
    err.code = 'ERR_CANCELED';
    return err;
  };

  if (signal.aborted) {
    return Promise.reject(createCancelError());
  }

  return new Promise((resolve, reject) => {
    const onAbort = () => {
      reject(createCancelError());
    };
    signal.addEventListener('abort', onAbort, { once: true });
    cachePromise
      .then((res) => {
        signal.removeEventListener('abort', onAbort);
        resolve(res);
      })
      .catch((err) => {
        signal.removeEventListener('abort', onAbort);
        reject(err);
      });
  });
};

api.uploadFile = async (file, folder = 'avatars') => {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('folder', folder);
  const response = await api.post('/files/upload', formData, {
    headers: {
      'Content-Type': 'multipart/form-data',
    },
  });
  return response.data; // { success: true, data: { url: "..." } }
};
