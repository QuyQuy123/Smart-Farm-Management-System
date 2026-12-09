import styles from './CatalogPagination.module.css';

export function CatalogPagination({ pagination, label = 'dòng dữ liệu' }) {
  const { page, pageSize, totalPages, totalItems, onPageChange } = pagination;
  if (totalPages <= 1) return null;
  return <nav className={styles.pagination} aria-label={`Phân trang ${label}`}>
    <span>Hiển thị {(page - 1) * pageSize + 1}–{Math.min(page * pageSize, totalItems)} / {totalItems} {label}</span>
    <div className={styles.controls}>
      <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={page === 1} onClick={() => onPageChange(page - 1)}>Trước</button>
      <span aria-live="polite">Trang <strong>{page}</strong> / {totalPages}</span>
      <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={page === totalPages} onClick={() => onPageChange(page + 1)}>Sau</button>
    </div>
  </nav>;
}
