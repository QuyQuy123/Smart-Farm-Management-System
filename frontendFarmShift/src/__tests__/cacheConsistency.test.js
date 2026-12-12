import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DataCache, buildCacheKey, shouldSkipCache } from '../services/dataCache';
import { cachePolicyFor, CACHE_TTL } from '../services/cachePolicy';
const deferred = () => { let resolve, reject; const promise = new Promise((yes,no) => { resolve=yes; reject=no; }); return { promise, resolve, reject }; };
let cache, now;
beforeEach(() => { now = 1000000; vi.spyOn(Date,'now').mockImplementation(() => now); sessionStorage.clear(); localStorage.clear(); cache = new DataCache({ attachListeners:false }); cache.setUserScope('owner'); });
afterEach(() => { cache.destroy(); vi.restoreAllMocks(); });
describe('tab cache consistency', () => {
  it('uses the agreed TTL for each resource and bypasses live/security endpoints', () => {
    expect(cachePolicyFor('/brands').ttl).toBe(CACHE_TTL.catalog);
    expect(cachePolicyFor('/employees?role=A').ttl).toBe(CACHE_TTL.settings);
    expect(cachePolicyFor('/purchases/10').ttl).toBe(CACHE_TTL.transactions);
    expect(cachePolicyFor('/daily-plan?date=2026-12-12').ttl).toBe(CACHE_TTL.operations);
    expect(cachePolicyFor('/reports/summary').ttl).toBe(CACHE_TTL.reports);
    expect(cachePolicyFor('/user/profile').staleWhileRevalidate).toBe(false);
    ['/iot/telemetry/1','/role-permissions/me','/phone-camera/x','/barns/1/camera'].forEach(url => expect(shouldSkipCache(url)).toBe(true));
  });
  it('canonicalizes inline and object query parameters without mixing pages or filters', () => {
    expect(buildCacheKey('/purchases?b=2', { a:1 })).toBe('/purchases?a=1&b=2');
    cache.set('/customer-contacts?q=one&page=1', ['one']);
    expect(cache.peek('/customer-contacts?page=1&q=one')).toEqual(['one']);
    expect(cache.peek('/customer-contacts?page=2&q=one')).toBeNull();
    expect(cache.peek('/customer-contacts?page=1&q=two')).toBeNull();
  });
  it('returns fresh data without a request and shares one background refresh for expired data', async () => {
    cache.set('/inventory-items',['old']);
    const network=deferred(), fetcher=vi.fn(() => network.promise);
    expect(await cache.fetchWithCache('/inventory-items',fetcher,{ staleWhileRevalidate:true })).toEqual(['old']);
    expect(fetcher).not.toHaveBeenCalled();
    now += CACHE_TTL.transactions+1;
    const updated=vi.fn(); window.addEventListener('farmshift:cache-updated',updated);
    try {
      const reads=await Promise.all([1,2,3].map(() => cache.fetchWithCache('/inventory-items',fetcher,{ staleWhileRevalidate:true })));
      expect(reads).toEqual([['old'],['old'],['old']]); expect(fetcher).toHaveBeenCalledTimes(1);
      const fresh=cache.fetchWithCache('/inventory-items',fetcher,{ forceRefresh:true });
      network.resolve(['new']); expect(await fresh).toEqual(['new']);
      expect(cache.peek('/inventory-items')).toEqual(['new']); expect(updated).toHaveBeenCalledTimes(1);
    } finally { window.removeEventListener('farmshift:cache-updated',updated); }
  });
  it('retries an old in-flight read after a write instead of returning or caching the old result', async () => {
    const old=deferred(); const fetcher=vi.fn().mockImplementationOnce(() => old.promise).mockResolvedValue(['after write']);
    const request=cache.fetchWithCache('/inventory-items',fetcher); await Promise.resolve();
    cache.invalidateForMutation('/purchases/1/import-stock');
    const current=cache.fetchWithCache('/inventory-items',fetcher);
    old.resolve(['before write']);
    expect(await request).toEqual(['after write']); expect(await current).toEqual(['after write']);
    expect(cache.peek('/inventory-items')).toEqual(['after write']); expect(fetcher).toHaveBeenCalledTimes(2);
  });
  it('does not restore invalidated data when the fresh request fails', async () => {
    cache.set('/brands',['deleted']); cache.invalidateForMutation('/brands/1');
    await expect(cache.fetchWithCache('/brands',async () => { throw new Error('offline'); },{ staleWhileRevalidate:true })).rejects.toThrow('offline');
    expect(cache.peekStale('/brands')).toBeNull();
  });
  it('rejects delayed responses after logout or a different account signs in', async () => {
    const network=deferred(); const request=cache.fetchWithCache('/purchases',() => network.promise);
    await Promise.resolve(); cache.setUserScope('worker'); network.resolve(['owner private data']);
    await expect(request).rejects.toMatchObject({ code:'CACHE_SESSION_CHANGED' });
    expect(cache.peekStale('/purchases')).toBeNull();
  });
  it('keeps stale data briefly on network failure but removes it immediately on permission denial', async () => {
    cache.set('/purchases',['old']); now += CACHE_TTL.transactions+1;
    const failed=deferred(); await cache.fetchWithCache('/purchases',() => failed.promise,{ staleWhileRevalidate:true });
    failed.reject(new Error('offline')); await Promise.resolve(); await Promise.resolve(); await Promise.resolve();
    expect(cache.peekStale('/purchases')).toEqual(['old']);
    await Promise.resolve(); await Promise.resolve();
    const forbidden=deferred(); await cache.fetchWithCache('/purchases',() => forbidden.promise,{ staleWhileRevalidate:true });
    forbidden.reject({ response:{ status:403 } });
    await vi.waitFor(() => expect(cache.peekStale('/purchases')).toBeNull());
  });
  it('does not flush operational data for OCR previews or IoT log writes', () => {
    cache.set('/inventory-items',['stock']); cache.set('/purchases',['invoice']); cache.set('/barns/1/iot-events',['log']);
    cache.invalidateForMutation('/purchases/ocr'); cache.invalidateForMutation('/barns/1/iot-events');
    expect(cache.peek('/inventory-items')).toEqual(['stock']); expect(cache.peek('/purchases')).toEqual(['invoice']); expect(cache.peek('/barns/1/iot-events')).toBeNull();
  });
  it('does not serve stale snapshots indefinitely', async () => {
    cache.set('/inventory-items',['too old']); now += CACHE_TTL.transactions+cachePolicyFor('/inventory-items').staleMs+1;
    const fetcher=vi.fn().mockResolvedValue(['fresh']);
    expect(cache.peekStale('/inventory-items')).toBeNull();
    expect(await cache.fetchWithCache('/inventory-items',fetcher,{ staleWhileRevalidate:true })).toEqual(['fresh']);
  });
});
