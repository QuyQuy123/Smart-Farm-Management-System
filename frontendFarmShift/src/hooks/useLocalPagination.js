import { useEffect, useState } from 'react';

export function useLocalPagination(rows, { resetKey = '', loading = false, pageSize = 7 } = {}) {
  const [state, setState] = useState({ key: resetKey, page: 1 });
  const totalPages = Math.max(1, Math.ceil(rows.length / pageSize));
  const page = state.key === resetKey ? Math.min(state.page, totalPages) : 1;
  useEffect(() => {
    setState(previous => {
      if (previous.key !== resetKey) return { key: resetKey, page: 1 };
      if (!loading && previous.page > totalPages) return { ...previous, page: totalPages };
      return previous;
    });
  }, [resetKey, totalPages, loading]);
  return {
    page, pageSize, totalPages, totalItems: rows.length,
    items: rows.slice((page - 1) * pageSize, page * pageSize),
    onPageChange: next => setState({ key: resetKey, page: Math.max(1, Math.min(next, totalPages)) }),
  };
}
