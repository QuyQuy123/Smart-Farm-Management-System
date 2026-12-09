import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { useLocalPagination } from '../hooks/useLocalPagination';

describe('Local catalog pagination', () => {
  const rows = Array.from({ length: 15 }, (_, id) => ({ id }));

  it('preserves the selected page through loading and clamps it after a real deletion', () => {
    const { result, rerender } = renderHook(props => useLocalPagination(props.rows, { loading: props.loading }), {
      initialProps: { rows, loading: false },
    });
    act(() => result.current.onPageChange(3));
    expect(result.current.items).toEqual([rows[14]]);
    rerender({ rows: [], loading: true });
    rerender({ rows, loading: false });
    expect(result.current.page).toBe(3);
    rerender({ rows: rows.slice(0, 14), loading: false });
    expect(result.current.page).toBe(2);
    expect(result.current.items).toHaveLength(7);
    rerender({ rows, loading: false });
    expect(result.current.page).toBe(2);
  });

  it('returns to page one after changing filters and after clearing them', () => {
    const { result, rerender } = renderHook(props => useLocalPagination(props.rows, { resetKey: props.filter }), {
      initialProps: { rows, filter: '' },
    });
    act(() => result.current.onPageChange(3));
    rerender({ rows: rows.slice(0, 1), filter: 'search' });
    expect(result.current.page).toBe(1);
    rerender({ rows, filter: '' });
    expect(result.current.page).toBe(1);
    expect(result.current.items).toEqual(rows.slice(0, 7));
  });
});
