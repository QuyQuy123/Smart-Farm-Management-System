// src/services/dataCache.js
// Centralized Smart Client-Side Data Cache Engine for FarmShift
// Supports RAM (Map) + sessionStorage, in-flight deduplication, and cross-module invalidation matrix.
import { cachePolicyFor } from './cachePolicy';
import { clearAiChatStorage } from '../utils/aiChatStorage';

export const DEFAULT_TTL_MS = 5 * 60 * 1000; // 5 minutes
const STORAGE_PREFIX = 'farmshift_cache:';

export const INVALIDATION_MATRIX = {
  '/employees': [
    '/employees',
    '/users',
    '/user/all',
    '/user/profile',
    '/account',
    '/accounts',
    '/work-assignments',
    '/warehouse-responsibilities',
    '/barn-responsibilities'
  ],
  '/user/profile': [
    '/user/profile',
    '/user/all',
    '/employees',
    '/account'
  ],
  '/user/avatar': [
    '/user/profile',
    '/user/all',
    '/employees',
    '/account'
  ],
  '/purchases': [
    '/purchases',
    '/inventory-items',
    '/inventory',
    '/warehouse-categories',
    '/warehouses',
    '/product-categories',
    '/product-types',
    '/products',
    '/measurement-units',
    '/units',
    '/suppliers',
    '/debts',
    '/cycles',
    '/flocks',
    '/barns',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/suppliers': [
    '/suppliers',
    '/purchases',
    '/debts'
  ],
  '/purchase-tags': [
    '/purchase-tags',
    '/suppliers',
    '/purchases'
  ],
  '/internal-stock': [
    '/internal-stock',
    '/inventory-items',
    '/inventory',
    '/warehouse-categories',
    '/warehouses',
    '/product-categories',
    '/cycles',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/inventory-items': [
    '/inventory-items',
    '/inventory',
    '/warehouse-categories',
    '/warehouses',
    '/product-categories',
    '/product-types',
    '/products',
    '/measurement-units',
    '/units',
    '/brands',
    '/purchases',
    '/internal-stock',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/warehouse-categories': [
    '/warehouse-categories',
    '/warehouses',
    '/warehouse-responsibilities',
    '/inventory-items',
    '/inventory',
    '/internal-stock',
    '/purchases',
    '/farm-areas',
    '/areas',
    '/work-assignments',
    '/daily-plan',
    '/daily-plans',
    '/cycles',
    '/journal',
    '/today-tasks',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/warehouses': [
    '/warehouse-categories',
    '/warehouses',
    '/warehouse-responsibilities',
    '/inventory-items',
    '/inventory',
    '/internal-stock',
    '/purchases',
    '/ai/suggestions'
  ],
  '/product-categories': [
    '/product-categories',
    '/inventory-items',
    '/inventory',
    '/purchases',
    '/internal-stock',
    '/ai/suggestions'
  ],
  '/product-types': [
    '/product-types',
    '/product-categories',
    '/suppliers',
    '/purchases'
  ],
  '/measurement-units': [
    '/measurement-units',
    '/inventory-items',
    '/purchases'
  ],
  '/brands': [
    '/brands',
    '/inventory-items',
    '/purchases'
  ],
  '/barns': [
    '/purchases', '/suppliers', '/debts', '/sales', '/customer-contacts',
    '/barn-responsibilities',
    '/warehouse-responsibilities',
    '/work-assignments',
    '/daily-plan',
    '/barns',
    '/farm-areas',
    '/areas',
    '/cycles',
    '/flocks',
    '/journal',
    '/today-tasks',
    '/daily-plans',
    '/dashboard',
    '/reports',
    '/ai/suggestions'
  ],
  '/farm-areas': [
    '/farm-areas',
    '/areas',
    '/barns',
    '/warehouse-categories',
    '/warehouses',
    '/warehouse-responsibilities',
    '/inventory-items',
    '/inventory',
    '/today-tasks',
    '/daily-plans',
    '/daily-plan',
    '/barn-responsibilities',
    '/work-assignments',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/areas': [
    '/farm-areas',
    '/areas',
    '/barns',
    '/warehouse-categories',
    '/warehouses',
    '/warehouse-responsibilities',
    '/inventory-items',
    '/inventory',
    '/today-tasks',
    '/daily-plans',
    '/daily-plan',
    '/barn-responsibilities',
    '/work-assignments',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/cycles': [
    '/purchases', '/suppliers', '/debts', '/sales', '/customer-contacts',
    '/daily-plan',
    '/inventory-items',
    '/inventory',
    '/cycles',
    '/cycles/history',
    '/barns',
    '/flocks',
    '/journal',
    '/today-tasks',
    '/daily-plans',
    '/dashboard',
    '/reports',
    '/ai/suggestions'
  ],
  '/diseases': [
    '/cycles',
    '/cycles/history',
    '/inventory-items',
    '/inventory',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/flocks': [
    '/flocks',
    '/purchases',
    '/debts',
    '/suppliers',
    '/cycles',
    '/barns',
    '/journal',
    '/today-tasks',
    '/daily-plans',
    '/daily-plan',
    '/dashboard',
    '/reports',
    '/ai/suggestions'
  ],
  '/journal': [
    '/journal',
    '/today-tasks',
    '/daily-plans',
    '/inventory-items',
    '/inventory',
    '/barns',
    '/cycles',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/today-tasks': [
    '/today-tasks',
    '/journal',
    '/daily-plans',
    '/inventory-items',
    '/inventory',
    '/barns',
    '/cycles',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/daily-plans': [
    '/daily-plans',
    '/today-tasks',
    '/journal',
    '/inventory-items',
    '/inventory',
    '/barns',
    '/cycles',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/sales-orders': [
    '/sales-orders',
    '/sales',
    '/debts',
    '/flocks',
    '/customer-contacts',
    '/customers',
    '/barns',
    '/cycles',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/sales': [
    '/sales-orders',
    '/sales',
    '/debts',
    '/flocks',
    '/customer-contacts',
    '/customers',
    '/barns',
    '/cycles',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/customer-contacts': [
    '/customer-contacts',
    '/customers',
    '/sales-orders',
    '/sales'
  ],
  '/customers': [
    '/customer-contacts',
    '/customers',
    '/sales-orders',
    '/sales'
  ],
  '/reports': [
    '/reports',
    '/dashboard'
  ],
  '/dashboard': [
    '/dashboard'
  ],
  '/users': [
    '/users',
    '/user/all',
    '/employees',
    '/accounts',
    '/work-assignments'
  ],
  '/work-tasks': [
    '/work-tasks',
    '/work-assignments',
    '/daily-plan',
    '/daily-plans',
    '/today-tasks',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/work-assignments': [
    '/work-assignments',
    '/warehouse-responsibilities',
    '/daily-plans',
    '/today-tasks',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/debts': [
    '/debts',
    '/purchases',
    '/suppliers',
    '/reports',
    '/dashboard',
    '/ai/suggestions'
  ],
  '/transfer-categories': [
    '/transfer-categories',
    '/internal-stock'
  ],
  '/farming-programs': [
    '/farming-programs',
    '/cycles',
    '/daily-plan',
    '/daily-plans',
    '/today-tasks',
    '/barns',
    '/ai/suggestions'
  ],
  '/specifications': [
    '/specifications',
    '/inventory-items',
    '/purchases'
  ],
  '/warehouse-responsibilities': [
    '/warehouse-responsibilities',
    '/warehouse-categories',
    '/warehouses'
  ],
  '/farm': [
    '/farm',
    '/settings',
    '/daily-plan',
    '/daily-plans',
    '/today-tasks',
    '/cycles'
  ],
  '/push/preferences': [
    '/push/preferences'
  ]
};

export const buildCacheKey = (url, params) => {
  const [path, query = ''] = String(url || '').split('#')[0].split('?');
  const search = new URLSearchParams(query);
  Object.keys(params || {}).sort().forEach(key => {
    const value = params[key];
    if (value === undefined || value === null || value === '') return;
    search.delete(key);
    if (Array.isArray(value)) value.forEach(item => search.append(`${key}[]`, String(item)));
    else search.set(key, value instanceof Date ? value.toISOString() : String(value));
  });
  search.sort();
  return search.size ? `${path}?${search}` : path;
};
export const normalizeCacheKey = key => {
  if (!key) return '';
  let result = buildCacheKey(String(key).trim());
  if (!result.startsWith('/')) result = '/' + result;
  if (!result.startsWith('/api/') && !result.startsWith('/api?') && result !== '/api') result = '/api' + result;
  return result;
};

export const shouldSkipCache = (url, config = {}) => {
  if (!url) return true;
  if (config.skipCache === true) return true;
  if (/^https?:/i.test(String(url))) return true;
  const lowerUrl = String(url).toLowerCase().split('?')[0];
  if (lowerUrl.includes('/auth/')) return true;
  if (/\/(role-permissions|iot|phone-camera)(\/|$)/.test(lowerUrl) || /\/(camera|control-permission)(\?|$)/.test(lowerUrl)) return true;
  if (/\/push\/(status|devices|public-key)/.test(lowerUrl)) return true;
  if ((lowerUrl.includes('/ai/') && !lowerUrl.includes('/ai/suggestions')) || lowerUrl.includes('/voice/')) return true;
  if (lowerUrl.includes('/files/upload') || lowerUrl.includes('/export') || lowerUrl.includes('/excel-template')) return true;
  if (config.responseType === 'blob' || config.responseType === 'arraybuffer') return true;
  return false;
};

export const getPersistedTab = (key, defaultTab) => {
  if (typeof window === 'undefined') return defaultTab;
  if (globalThis.process?.env?.NODE_ENV === 'test' || globalThis.process?.env?.VITEST) {
    return defaultTab;
  }
  try {
    return window.sessionStorage?.getItem(key) || defaultTab;
  } catch {
    return defaultTab;
  }
};

export const setPersistedTab = (key, tab) => {
  if (typeof window === 'undefined') return;
  if (globalThis.process?.env?.NODE_ENV === 'test' || globalThis.process?.env?.VITEST) {
    return;
  }
  try {
    window.sessionStorage?.setItem(key, tab);
  } catch {
    /* ignore storage errors */
  }
};

const matchesPrefixBoundary = (key, prefix) => {
  const cleanP = String(prefix || '').replace(/^\/api/, '');
  const cleanK = String(key || '').replace(/^\/api/, '');
  if (!cleanP) return false;
  return cleanK === cleanP || cleanK.startsWith(cleanP + '/') || cleanK.startsWith(cleanP + '?');
};

export class DataCache {
  constructor(options = {}) {
    this.memoryCache = new Map();
    this.inFlightPromises = new Map();
    this.currentScope = null;
    this.clearEpoch = 0;
    this.revisions = new Map();
    if (options.attachListeners !== false) {
      this.initGlobalListeners();
    }
  }

  getUserScope() {
    if (this.currentScope) return this.currentScope;
    try {
      if (typeof window === 'undefined') return 'anonymous';
      const token = window.localStorage?.getItem('token') || window.sessionStorage?.getItem('token');
      if (!token) return 'anonymous';
      const parts = token.split('.');
      if (parts.length === 3) {
        const b64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
        const padded = b64 + '='.repeat((4 - (b64.length % 4)) % 4);
        const payload = JSON.parse(atob(padded));
        return payload.sub || payload.email || token.slice(0, 16);
      }
      return token.slice(0, 16);
    } catch {
      return 'anonymous';
    }
  }

  setUserScope(scope) {
    if (this.currentScope && this.currentScope !== scope) {
      this.clearAll();
    }
    this.currentScope = scope;
  }

  getEntry(key, { allowStale = false } = {}) {
    const normalized = normalizeCacheKey(key);
    const scope = this.getUserScope();
    let entry = this.memoryCache.get(normalized);
    if (!entry) {
      try {
        const raw = typeof window !== 'undefined' && window.sessionStorage?.getItem(STORAGE_PREFIX + normalized);
        if (raw) {
          entry = JSON.parse(raw);
          if (entry.data?.__isAxios) entry.data = { data: entry.data.data, status: entry.data.status, statusText: entry.data.statusText || 'OK', headers: {}, config: {} };
        }
      } catch { /* A corrupt or unavailable storage entry is a cache miss. */ }
    }
    if (!entry) return null;
    const policy = cachePolicyFor(normalized);
    const ttl = entry.policyVersion === 2 ? entry.ttl : Math.min(entry.ttl || policy.ttl, policy.ttl);
    const age = Date.now() - entry.timestamp;
    if (entry.userScope !== scope || !Number.isFinite(age) || age < 0 || age >= ttl + policy.staleMs) {
      this.delete(normalized);
      return null;
    }
    this.memoryCache.set(normalized, entry);
    return age < ttl || allowStale ? entry : null;
  }

  get(key) {
    const entry = this.getEntry(key);
    return entry ? entry.data : null;
  }

  peek(key, options) {
    const entry = this.getEntry(key, options);
    if (!entry) return null;
    let raw = entry.data;
    if (raw && typeof raw === 'object' && 'data' in raw && 'status' in raw) {
      raw = raw.data;
    }
    if (raw && typeof raw === 'object' && 'success' in raw && 'data' in raw) {
      return raw.data;
    }
    return raw;
  }

  peekStale(key) { return this.peek(key, { allowStale: true }); }

  peekData(key) {
    return this.peek(key);
  }

  set(key, data, customTtl, explicitScope) {
    const normalized = normalizeCacheKey(key);
    const ttl = typeof customTtl === 'number' && customTtl > 0 ? customTtl : cachePolicyFor(normalized).ttl;
    const entry = {
      data,
      policyVersion: 2,
      timestamp: Date.now(),
      ttl,
      userScope: explicitScope || this.getUserScope()
    };

    this.memoryCache.delete(normalized);
    this.memoryCache.set(normalized, entry);
    while (this.memoryCache.size > 200) this.delete(this.memoryCache.keys().next().value);

    try {
      if (typeof window !== 'undefined' && window.sessionStorage) {
        const payloadToStore = (data && typeof data === 'object' && 'data' in data && 'status' in data)
          ? { __isAxios: true, data: data.data, status: data.status, statusText: data.statusText }
          : data;
        const storageItem = {
          data: payloadToStore,
          policyVersion: 2,
          timestamp: entry.timestamp,
          ttl: entry.ttl,
          userScope: entry.userScope
        };
        window.sessionStorage.setItem(STORAGE_PREFIX + normalized, JSON.stringify(storageItem));
      }
    } catch {
      // Ignore quota or circular structure errors
    }
  }

  delete(key) {
    const normalized = normalizeCacheKey(key);
    this.revisions.set(normalized, (this.revisions.get(normalized) || 0) + 1);
    this.inFlightPromises.delete(normalized);
    this.memoryCache.delete(normalized);
    try {
      if (typeof window !== 'undefined' && window.sessionStorage) {
        window.sessionStorage.removeItem(STORAGE_PREFIX + normalized);
      }
    } catch {
      // Ignore
    }
  }

  invalidateByPrefix(prefixes, meta = {}) {
    const list = (Array.isArray(prefixes) ? prefixes : [prefixes])
      .filter(Boolean)
      .map(p => normalizeCacheKey(p));

    if (list.length === 0) return;

    for (const key of new Set([...this.memoryCache.keys(), ...this.inFlightPromises.keys()])) {
      if (list.some(prefix => matchesPrefixBoundary(key, prefix))) {
        this.revisions.set(key, (this.revisions.get(key) || 0) + 1);
        this.inFlightPromises.delete(key);
      }
    }
    // Delete in RAM
    for (const k of this.memoryCache.keys()) {
      if (list.some(prefix => matchesPrefixBoundary(k, prefix))) {
        this.memoryCache.delete(k);
      }
    }

    // Delete in sessionStorage
    try {
      if (typeof window !== 'undefined' && window.sessionStorage) {
        const keysToRemove = [];
        for (let i = 0; i < window.sessionStorage.length; i++) {
          const itemKey = window.sessionStorage.key(i);
          if (itemKey && itemKey.startsWith(STORAGE_PREFIX)) {
            const rawKey = itemKey.slice(STORAGE_PREFIX.length);
            if (list.some(prefix => matchesPrefixBoundary(rawKey, prefix))) {
              keysToRemove.push(itemKey);
            }
          }
        }
        keysToRemove.forEach(k => window.sessionStorage.removeItem(k));
      }
    } catch {
      // Ignore
    }

    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('farmshift:cache-invalidated', { detail: { prefixes, ...meta } }));
    }
  }

  invalidateForMutation(url, meta = {}) {
    if (!url) return;
    const cleanUrl = String(url).split('?')[0].replace(/^\/api/, '');
    if (/\/(ocr|preview|transcribe)(\/|$)/.test(cleanUrl)) return;
    if (cleanUrl.includes('/iot-events')) {
      this.invalidateByPrefix([cleanUrl.split('/iot-events')[0] + '/iot-events'], meta);
      return;
    }
    const matchedPrefixes = new Set();

    for (const [triggerPrefix, targets] of Object.entries(INVALIDATION_MATRIX)) {
      const cleanTrigger = triggerPrefix.replace(/^\/api/, '');
      if (cleanUrl === cleanTrigger || cleanUrl.startsWith(cleanTrigger + '/')) {
        targets.forEach(t => matchedPrefixes.add(t));
      }
    }

    if (matchedPrefixes.size === 0) {
      // Fallback: invalidate the base resource
      const segments = cleanUrl.split('/').filter(Boolean);
      if (segments.length > 0) {
        matchedPrefixes.add('/' + segments[0]);
      }
    }

    if (matchedPrefixes.size > 0) {
      this.invalidateByPrefix([...matchedPrefixes], meta);
    }
  }

  invalidateAllFarmData(meta = {}) {
    this.invalidateByPrefix([
      '/purchases',
      '/debts',
      '/inventory-items',
      '/inventory',
      '/warehouse-categories',
      '/warehouses',
      '/warehouse-responsibilities',
      '/suppliers',
      '/purchase-tags',
      '/internal-stock',
      '/barns',
      '/barn-responsibilities',
      '/work-assignments',
      '/farm-areas',
      '/areas',
      '/farming-programs',
      '/cycles',
      '/flocks',
      '/daily-plan',
      '/daily-plans',
      '/journal',
      '/today-tasks',
      '/sales-orders',
      '/sales',
      '/customer-contacts',
      '/customers',
      '/reports',
      '/dashboard',
      '/ai/suggestions'
    ], meta);
  }

  clearAll() {
    this.clearEpoch += 1;
    this.memoryCache.clear();
    this.inFlightPromises.clear();
    this.revisions.clear();
    this.currentScope = null;
    try {
      if (typeof window !== 'undefined' && window.sessionStorage) {
        const keysToRemove = [];
        for (let i = 0; i < window.sessionStorage.length; i++) {
          const itemKey = window.sessionStorage.key(i);
          if (itemKey && (itemKey.startsWith(STORAGE_PREFIX) || itemKey.startsWith('farmshift_tab') || itemKey.includes('Tab'))) {
            keysToRemove.push(itemKey);
          }
        }
        keysToRemove.forEach(k => window.sessionStorage.removeItem(k));
      }
    } catch {
      // Ignore
    }
    clearAiChatStorage();
    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('farmshift:cache-cleared'));
    }
  }

  async fetchWithCache(key, fetcherFn, options = {}) {
    const normalized = normalizeCacheKey(key);
    const { forceRefresh = false, staleWhileRevalidate = false, ttl = cachePolicyFor(normalized).ttl } = options;
    if (!forceRefresh) {
      const fresh = this.getEntry(normalized);
      if (fresh) return fresh.data;
    }
    const stale = !forceRefresh && staleWhileRevalidate ? this.getEntry(normalized, { allowStale: true }) : null;
    let request = this.inFlightPromises.get(normalized);
    if (!request) {
      const scope = this.getUserScope(), epoch = this.clearEpoch, revision = this.revisions.get(normalized) || 0;
      let promise;
      const stillSameSession = () => this.clearEpoch === epoch && this.getUserScope() === scope;
      const discarded = () => Object.assign(new Error('Phiên dữ liệu đã thay đổi.'), { code: 'CACHE_SESSION_CHANGED', name: 'CanceledError' });
      const retryAfterMutation = () => this.fetchWithCache(normalized, fetcherFn, { ...options, forceRefresh: true, staleWhileRevalidate: false });
      promise = Promise.resolve().then(fetcherFn).then(result => {
        if (!stillSameSession()) throw discarded();
        if ((this.revisions.get(normalized) || 0) !== revision) return retryAfterMutation();
        this.set(normalized, result, ttl, scope);
        if (stale && typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('farmshift:cache-updated', { detail: { key: normalized, prefixes: [normalized], source: 'cache-refresh' } }));
        return result;
      }).catch(error => {
        if (!stillSameSession()) throw discarded();
        if ((this.revisions.get(normalized) || 0) !== revision) return retryAfterMutation();
        if ([401,403,404,410].includes(error?.response?.status)) {
          this.delete(normalized);
          if (stale && typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('farmshift:cache-updated', { detail: { key: normalized, prefixes: [normalized], source: 'cache-refresh', error } }));
          throw error;
        }
        throw error;
      }).finally(() => {
        if (this.inFlightPromises.get(normalized) === promise) this.inFlightPromises.delete(normalized);
      });
      this.inFlightPromises.set(normalized, promise);
      request = promise;
    }
    if (stale) { request.catch(() => {}); return stale.data; }
    return request;
  }

  initGlobalListeners() {
    if (typeof window === 'undefined') return;

    this.aiActionListener = (event) => {
      const detail = event?.detail;
      if (!detail) return;
      const isNavigation = Boolean(detail.actionType && (detail.actionType.startsWith('NAVIGATE') || detail.actionType === 'NONE'));
      const isMutation = (detail.executed || (detail.actionType && !isNavigation)) && !isNavigation;
      if (isMutation) {
        this.invalidateAllFarmData();
      }
    };

    this.unauthorizedListener = () => {
      this.clearAll();
    };

    window.addEventListener('farmshift:ai-action', this.aiActionListener);
    window.addEventListener('unauthorized', this.unauthorizedListener);
  }

  destroy() {
    if (typeof window !== 'undefined') {
      if (this.aiActionListener) window.removeEventListener('farmshift:ai-action', this.aiActionListener);
      if (this.unauthorizedListener) window.removeEventListener('unauthorized', this.unauthorizedListener);
    }
    this.clearAll();
  }
}

export const dataCache = new DataCache();
