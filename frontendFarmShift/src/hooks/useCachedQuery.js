import { useState, useEffect, useCallback, useRef } from 'react';
import { dataCache, normalizeCacheKey } from '../services/dataCache';

const unwrap = result => result && typeof result === 'object' && 'data' in result && 'status' in result ? (result.data?.data ?? result.data) : result;
export function useCachedQuery(key, fetcherFn, options = {}) {
  const { ttl, enabled = true, deps = [], forceRefresh = false, apiManaged = false } = options;
  const normalized = normalizeCacheKey(key);
  const fetcher = useRef(fetcherFn); fetcher.current = fetcherFn;
  const currentKey = useRef(normalized); currentKey.current = normalized;
  const requestId = useRef(0);
  const [state, setState] = useState(() => ({ key: normalized, data: dataCache.peekStale(normalized), loading: enabled && dataCache.peekStale(normalized) === null, error: null }));
  const load = useCallback(async (force = false) => {
    const request = ++requestId.current;
    const epoch = dataCache.clearEpoch;
    const cached = force ? null : dataCache.peekStale(normalized);
    setState(previous => ({ key: normalized, data: cached ?? (previous.key === normalized ? previous.data : null), loading: cached === null, error: null }));
    try {
      if (force && apiManaged) dataCache.delete(normalized);
      const result = apiManaged ? await fetcher.current() : await dataCache.fetchWithCache(normalized, () => fetcher.current(), { ttl, forceRefresh: force, staleWhileRevalidate: true });
      const value = dataCache.peek(normalized) ?? unwrap(result);
      if (request === requestId.current && currentKey.current === normalized && epoch === dataCache.clearEpoch) setState({ key: normalized, data: value, loading: false, error: null });
      return value;
    } catch (error) {
      if (request === requestId.current && currentKey.current === normalized && epoch === dataCache.clearEpoch) setState(previous => ({ ...previous, data: [401,403].includes(error?.response?.status) ? null : previous.data, loading: false, error }));
      throw error;
    }
  }, [normalized, ttl, apiManaged]);
  useEffect(() => {
    if (!enabled) return undefined;
    load(forceRefresh).catch(() => {});
    return () => { requestId.current++; };
    // Resource-specific dependencies select a new server query or a new CRUD revision.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [load, enabled, forceRefresh, ...deps]);
  useEffect(() => {
    if (!enabled) return undefined;
    const updated = event => {
      if (normalizeCacheKey(event.detail?.key) !== normalized) return;
      if (event.detail?.error) { requestId.current++; setState({ key: normalized, data: null, loading: false, error: event.detail.error }); return; }
      const value = dataCache.peek(normalized);
      if (value !== null) setState({ key: normalized, data: value, loading: false, error: null });
    };
    const invalidated = event => {
      const raw = event.detail?.prefixes || [];
      const prefixes = Array.isArray(raw) ? raw : [raw];
      if (prefixes.some(prefix => { const p = normalizeCacheKey(prefix); return normalized === p || normalized.startsWith(p + '/') || normalized.startsWith(p + '?'); })) load().catch(() => {});
    };
    const cleared = () => { requestId.current++; setState({ key: normalized, data: null, loading: true, error: null }); };
    window.addEventListener('farmshift:cache-updated', updated);
    window.addEventListener('farmshift:cache-invalidated', invalidated);
    window.addEventListener('farmshift:cache-cleared', cleared);
    return () => {
      window.removeEventListener('farmshift:cache-updated', updated);
      window.removeEventListener('farmshift:cache-invalidated', invalidated);
      window.removeEventListener('farmshift:cache-cleared', cleared);
    };
  }, [normalized, enabled, load]);
  const visible = state.key === normalized ? state : { data: dataCache.peekStale(normalized), loading: enabled && dataCache.peekStale(normalized) === null, error: null };
  return { ...visible, refetch: () => load(true) };
}
