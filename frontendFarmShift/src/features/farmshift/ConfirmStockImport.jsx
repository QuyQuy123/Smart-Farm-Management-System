import { useEffect, useRef, useState } from 'react';
import { PackageCheck, X } from 'lucide-react';
import styles from './WarehouseCategoriesView.module.css';
import confirmStyles from './ConfirmStockImport.module.css';
import { getSystemMessage } from '../../constants/systemMessages';
import { PurchaseWarehouseSelect } from './PurchaseWarehouseSelect';

export function ConfirmStockImport({ invoice, onClose, onConfirm }) {
  const dialog = useRef(null), pending = useRef(false);
  const [saving, setSaving] = useState(false), [error, setError] = useState('');
  const [items, setItems] = useState(() => (invoice.items || []).map(item => ({ ...item })));
  const [ready, setReady] = useState({});
  const hasDestinations = items.length > 0 && items.every((item, index) => ready[index]);
  useEffect(() => {
    const element = dialog.current, previous = document.body.style.overflow;
    element.showModal(); document.body.style.overflow = 'hidden';
    return () => { element.close(); document.body.style.overflow = previous; };
  }, []);
  async function confirm(event) {
    event.preventDefault();
    if (pending.current || !hasDestinations) return;
    pending.current = true; setSaving(true); setError('');
    try {
      const success = await onConfirm(items.map(item => ({ itemId: item.id, warehouseId: item.warehouseId ? Number(item.warehouseId) : null })));
      if (success) { onClose(); return; }
      setError(getSystemMessage('MSG04'));
    } catch { setError(getSystemMessage('MSG04')); }
    pending.current = false; setSaving(false);
  }
  return <dialog ref={dialog} className={`${styles.dialog} ${confirmStyles.stockDialog}`} aria-labelledby="stock-confirm-title" aria-describedby="stock-confirm-description"
    onKeyDown={event => { event.stopPropagation(); }}
    onCancel={event => { event.preventDefault(); }}>
    <section className={`${styles.modal} ${confirmStyles.stockModal}`}>
      <header className={`${styles.modalHeader} ${confirmStyles.stockHeader}`}><h2 id="stock-confirm-title">Xác nhận nhập kho</h2><button type="button" className={styles.iconButton} aria-label="Đóng xác nhận nhập kho" onClick={onClose} disabled={saving}><X size={18} /></button></header>
      <form onSubmit={confirm}>
      <div className={`${styles.modalBody} ${confirmStyles.stockBody}`}>
        <p id="stock-confirm-description" className={confirmStyles.description}>Kiểm tra kho nhận từng mặt hàng của hóa đơn <strong>{invoice.code}</strong> trước khi nhập kho.</p>
        {items.map((item, index) => <div key={item.id} className={confirmStyles.itemRow}>
          <p><strong>{item.name}</strong> · {Number(item.qty).toLocaleString('vi-VN')} {item.unit}</p>
          <PurchaseWarehouseSelect label={`Kho nhận dòng ${index + 1}`} value={item.warehouseId} required disabled={saving}
            onReady={value => setReady(previous => previous[index] === value ? previous : { ...previous, [index]: value })}
            onChange={value => setItems(rows => rows.map((row, i) => i === index ? { ...row, warehouseId: value } : row))} />
        </div>)}
        {error && <p role="alert" className={styles.error}>{error}</p>}
      </div>
      <footer className={`${styles.footer} ${confirmStyles.stockFooter}`}><button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={onClose} disabled={saving}>Từ chối</button><button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={saving || !hasDestinations} aria-busy={saving}><PackageCheck size={16} />{saving ? 'Đang xác nhận...' : 'Đồng ý'}</button></footer>
      </form>
    </section>
  </dialog>;
}
