import React from 'react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { act, cleanup, render, screen, waitFor } from '@testing-library/react';
import { api } from '../utils/api';
import { dataCache } from '../services/dataCache';
import { CACHE_TTL } from '../services/cachePolicy';
import { useCachedQuery } from '../hooks/useCachedQuery';

const originalAdapter = api.defaults.adapter;
let rows, reads, now, pending;
const response = (config, value) => ({ config, status: 200, statusText: 'OK', headers: {}, data: { success: true, data: structuredClone(value) } });
function Tab() {
  const { data, loading } = useCachedQuery('/brands', () => api.get('/brands'), { apiManaged: true });
  return <div>{loading && !data ? 'Loading' : (data || []).map(row => row.name).join(',')}</div>;
}
beforeEach(() => {
  dataCache.clearAll();
  rows = [{ id: 1, name: 'Initial' }]; reads = 0; pending = null; now = Date.now();
  vi.spyOn(Date, 'now').mockImplementation(() => now);
  api.defaults.adapter = async config => {
    if (config.method === 'get') {
      reads++;
      if (pending) return new Promise(resolve => { pending.resolve = () => resolve(response(config, rows)); });
    } else if (config.method === 'post') rows.push({ id: 2, name: 'Created' });
    else if (config.method === 'put') rows[0].name = 'Edited';
    else if (config.method === 'delete') rows = rows.filter(row => row.id !== 2);
    return response(config, rows);
  };
});
afterEach(() => { cleanup(); api.defaults.adapter = originalAdapter; dataCache.clearAll(); vi.restoreAllMocks(); });

it('opens a fresh tab instantly without another server read', async () => {
  const first = render(<Tab />);
  await screen.findByText('Initial');
  first.unmount();
  render(<Tab />);
  expect(screen.getByText('Initial')).toBeTruthy();
  expect(screen.queryByText('Loading')).toBeNull();
  await act(async () => {});
  expect(reads).toBe(1);
});

it('shows an expired snapshot while revalidating and then updates the mounted tab', async () => {
  const first = render(<Tab />);
  await screen.findByText('Initial');
  first.unmount();
  now += CACHE_TTL.catalog + 1;
  rows[0].name = 'Refreshed'; pending = {};
  render(<Tab />);
  expect(screen.getByText('Initial')).toBeTruthy();
  await waitFor(() => expect(pending.resolve).toBeTypeOf('function'));
  await act(async () => { pending.resolve(); });
  await screen.findByText('Refreshed');
  expect(reads).toBe(2);
});

it('refreshes mounted data after successful create, edit and delete requests', async () => {
  render(<Tab />);
  await screen.findByText('Initial');
  await act(async () => { await api.post('/brands', {}); });
  await screen.findByText('Initial,Created');
  await act(async () => { await api.put('/brands/1', {}); });
  await screen.findByText('Edited,Created');
  await act(async () => { await api.delete('/brands/2'); });
  await screen.findByText('Edited');
  expect(reads).toBe(4);
});
