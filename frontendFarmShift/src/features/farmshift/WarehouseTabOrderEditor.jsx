import { useEffect, useRef, useState } from 'react';
import { ArrowLeft, ArrowRight, GripVertical, X } from 'lucide-react';
import { updateWarehouseOrder } from '../../services/warehouseCategoryService';
import { sortWarehouseCategories } from '../../utils/warehouseCategoryOrder';
import { getSystemMessage } from '../../constants/systemMessages';
import styles from './WarehouseCategoriesView.module.css';

export function WarehouseTabOrderEditor({ categories, onClose, onSaved }) {
  const dialog = useRef(null), pending = useRef(false), dragged = useRef(null);
  const [rows, setRows] = useState(() => sortWarehouseCategories(categories));
  const [saving, setSaving] = useState(false), [error, setError] = useState('');
  const changed = rows.some((row, index) => row.id !== sortWarehouseCategories(categories)[index]?.id);
  useEffect(() => {
    const element = dialog.current, previous = document.body.style.overflow;
    element.showModal(); document.body.style.overflow = 'hidden';
    return () => { element.close(); document.body.style.overflow = previous; };
  }, []);
  function move(id, targetId) {
    if (saving || id === targetId) return;
    setRows(previous => {
      const next = [...previous], source = next.findIndex(row => row.id === id), target = next.findIndex(row => row.id === targetId);
      if (source < 0 || target < 0) return previous;
      next.splice(target, 0, next.splice(source, 1)[0]);
      return next;
    });
  }
  async function save(event) {
    event.preventDefault();
    if (pending.current || !changed) return;
    pending.current = true; setSaving(true); setError('');
    try { const saved = await updateWarehouseOrder(rows.map(row => row.id)); onSaved(saved); }
    catch (error) { setError(error.response?.data?.message || getSystemMessage('MSG04')); pending.current = false; setSaving(false); }
  }
  return <dialog ref={dialog} className={styles.dialog} aria-labelledby="warehouse-order-title" onCancel={event => { event.preventDefault(); if (!changed && !saving) onClose(); }}>
    <section className={styles.modal}>
      <header className={styles.modalHeader}><h2 id="warehouse-order-title">Sắp xếp kho</h2><button type="button" className={styles.iconButton} aria-label="Đóng sắp xếp kho" disabled={saving} onClick={onClose}><X size={18} /></button></header>
      <form onSubmit={save}>
        <div className={styles.modalBody}>
          <p>Kéo kho đến vị trí mong muốn hoặc dùng nút mũi tên. Thứ tự áp dụng cho tất cả kho và được đồng bộ giữa các thiết bị.</p>
          {error && <p role="alert" className={styles.error}>{error}</p>}
          <ol className={styles.orderList}>
            {rows.map((row, index) => <li key={row.id} draggable={!saving} className={styles.orderRow}
              onDragStart={event => { dragged.current = row.id; event.dataTransfer.setData('text/plain', String(row.id)); event.dataTransfer.effectAllowed = 'move'; }}
              onDragEnd={() => { dragged.current = null; }} onDragOver={event => event.preventDefault()}
              onDrop={event => { event.preventDefault(); move(dragged.current, row.id); dragged.current = null; }}>
              <GripVertical size={18} aria-hidden="true" /><span>{row.name}{row.generalWarehouse && <small className={styles.generalBadge}>Kho tổng</small>}</span>
              <button type="button" className={styles.iconButton} disabled={saving || index === 0} aria-label={`Đưa ${row.name} lên trước`} onClick={() => move(row.id, rows[index - 1]?.id)}><ArrowLeft size={16} /></button>
              <button type="button" className={styles.iconButton} disabled={saving || index === rows.length - 1} aria-label={`Đưa ${row.name} ra sau`} onClick={() => move(row.id, rows[index + 1]?.id)}><ArrowRight size={16} /></button>
            </li>)}
          </ol>
        </div>
        <footer className={styles.footer}><button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={saving} onClick={onClose}>Hủy</button><button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={saving || !changed} aria-busy={saving}>{saving ? 'Đang lưu...' : 'Lưu thứ tự'}</button></footer>
      </form>
    </section>
  </dialog>;
}
