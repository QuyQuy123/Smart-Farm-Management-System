// TTLs are shared by API requests, tab snapshots and background refreshes.
export const CACHE_TTL = Object.freeze({ catalog: 300000, settings: 120000, transactions: 30000, operations: 15000, reports: 60000 });
export function cachePolicyFor(key) {
  const path = String(key || '').split('?')[0].replace(/^\/api(?=\/|$)/, '');
  let ttl = CACHE_TTL.catalog;
  if (/^\/(reports)(\/|$)/.test(path)) ttl = CACHE_TTL.reports;
  else if (/^\/(employees|users|user|accounts|account|farm|settings|barn-responsibilities|warehouse-responsibilities|push)(\/|$)/.test(path)) ttl = CACHE_TTL.settings;
  else if (/^\/(inventory-items|inventory|purchases|sales|sales-orders|debts|internal-stock|dashboard|ai)(\/|$)/.test(path)) ttl = CACHE_TTL.transactions;
  else if (/^\/(barns|farm-areas|areas|cycles|flocks|daily-plan|daily-plans|work-tasks|work-assignments|journal|today-tasks)(\/|$)/.test(path)) ttl = CACHE_TTL.operations;
  return { ttl, staleWhileRevalidate: !/^\/(farm|user\/profile)$/.test(path), staleMs: Math.min(600000, Math.max(60000, ttl * 3)) };
}
