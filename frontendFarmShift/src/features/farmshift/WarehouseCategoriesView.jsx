import { useLocalPagination } from '../../hooks/useLocalPagination';
import { CatalogPagination } from '../../components/common/CatalogPagination';
import { useEffect, useRef, useState } from 'react';
import { Plus, Search, Eye, Pencil, Trash2, X, Warehouse, AlertCircle, AlertTriangle } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import { listWarehouseCategories, createWarehouseCategory, updateWarehouseCategory, deleteWarehouseCategory } from '../../services/warehouseCategoryService';
import { sortWarehouseCategories } from '../../utils/warehouseCategoryOrder';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';
import { filterWarehouses } from './farmAreaOptions';
import { AreaWarehouseFilter, KindTag } from './AreaWarehouseFilter';
import styles from './WarehouseCategoriesView.module.css';

const formatDate = value => value ? new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' }).format(new Date(value)) : '—';
const errorMessage = error => error.response?.data?.message || 'Không thể kết nối máy chủ. Vui lòng thử lại.';

function CategoryDialog({ mode, category, categories, onClose, onSaved, canEdit }) {
  const dialog = useRef(null), pending = useRef(false);
  const [name, setName] = useState(category?.name || '');
  const [description, setDescription] = useState(category?.description || '');
  const [generalWarehouse, setGeneralWarehouse] = useState(!!category?.generalWarehouse);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const readOnly = mode === 'view';
  const deleting = mode === 'delete';
  const [replacementId, setReplacementId] = useState('');
  const replacementOptions = categories.filter(row => row.id !== category?.id);
  const target = category?.generalWarehouse ? categories.find(row => String(row.id) === replacementId) : categories.find(row => row.generalWarehouse);
  const needsReplacement = deleting && category?.generalWarehouse && !replacementId;
  const title = { create: 'Thêm danh mục kho', edit: 'Chỉnh sửa danh mục kho', view: 'Chi tiết danh mục kho', delete: 'Xóa danh mục kho' }[mode];

  useEffect(() => {
    const element = dialog.current;
    const overflow = document.body.style.overflow;
    element.showModal();
    document.body.style.overflow = 'hidden';
    return () => { element.close(); document.body.style.overflow = overflow; };
  }, []);

  const submit = async event => {
    event.preventDefault();
    if (pending.current || needsReplacement) return;
    if (!deleting && !name.trim()) { setError('Vui lòng nhập tên danh mục kho.'); return; }
    pending.current = true; setSaving(true);
    setError('');
    try {
      if (deleting) {
        const response = replacementId ? await deleteWarehouseCategory(category.id, Number(replacementId)) : await deleteWarehouseCategory(category.id);
        const result = response?.data?.data;
        onSaved(result?.alreadyDeleted ? 'Kho này đã được xóa.' : `Đã xóa kho và chuyển toàn bộ hàng hóa về ${result?.targetWarehouseName || target?.name || 'Kho tổng'}.`);
        return;
      }
      else if (mode === 'edit') await updateWarehouseCategory(category.id, { name: name.trim(), description: description.trim(), ...(generalWarehouse ? { generalWarehouse: true } : {}) });
      else await createWarehouseCategory({ name: name.trim(), description: description.trim(), ...(generalWarehouse ? { generalWarehouse: true } : {}) });
      onSaved(deleting ? 'Đã xóa danh mục kho.' : 'Đã lưu danh mục kho thành công.');
    } catch (error) { setError(errorMessage(error)); pending.current = false; setSaving(false); }
  };

  const isDirty = (deleting && !!replacementId) || (!readOnly && !deleting && (
    name !== (category?.name || '') ||
    description !== (category?.description || '') || generalWarehouse !== !!category?.generalWarehouse
  ));

  return <dialog ref={dialog} className={styles.dialog} aria-labelledby="warehouse-category-title"
    onCancel={event => { event.preventDefault(); if (!saving && !isDirty) onClose(); }}
    onClick={event => { if (event.target === event.currentTarget && !saving && !isDirty) onClose(); }}>
    <section className={styles.modal}>
      <header className={styles.modalHeader}>
        <h2 id="warehouse-category-title">{title}</h2>
        <button type="button" className={styles.iconButton} onClick={onClose} disabled={saving} aria-label="Đóng"><X size={20} /></button>
      </header>
      <form onSubmit={submit}>
        <div className={styles.modalBody}>
          {error && <p role="alert" className={styles.error}><AlertCircle size={16} />{error}</p>}
          {deleting ? <>
            <p>Bạn muốn xóa kho <strong>{category.name}</strong> ({category.code})?</p>
            {category.generalWarehouse && <div className="farmshift-form-group">
              <label htmlFor="warehouse-delete-replacement">Kho tổng thay thế <span className={styles.required}>*</span></label>
              <select id="warehouse-delete-replacement" className="farmshift-form-control" required disabled={saving} value={replacementId} onChange={event => { setReplacementId(event.target.value); setError(''); }}>
                <option value="">Chọn kho nhận hàng và làm Kho tổng</option>
                {replacementOptions.map(row => <option value={row.id} key={row.id}>{row.name}</option>)}
              </select>
              {replacementOptions.length === 0 && <p>Đây là kho duy nhất. Hãy tạo một kho khác để nhận hàng trước khi xóa.</p>}
            </div>}
            <div role="note" aria-label="Lưu ý khi xóa kho" className={styles.deleteNotice}><AlertTriangle size={19} />
              <p>Toàn bộ hàng hóa còn trong kho sẽ được chuyển về <strong>{target ? `${target.name} (Kho tổng)` : category.generalWarehouse ? 'kho thay thế bạn chọn' : 'Kho tổng'}</strong>. Số lượng, đơn giá và lịch sử chứng từ được giữ nguyên. Các khu đang dùng kho này sẽ chuyển sang dùng kho nhận hàng.</p>
            </div>
          </> : <>
            {category && <div className={styles.metadata}><span>{category.code}</span><span>{category.itemCount} hàng hóa · {formatDate(category.createdAt)}</span></div>}
            <label htmlFor="warehouse-category-name">Tên danh mục {!readOnly && <span className={styles.required}>*</span>}</label>
            <input id="warehouse-category-name" className="farmshift-form-control" placeholder="Ví dụ: Kho cám" value={name} onChange={event => setName(event.target.value)} required maxLength={150} readOnly={readOnly} disabled={saving} />
            <label className={styles.generalToggle}><input type="checkbox" checked={generalWarehouse} onChange={event => setGeneralWarehouse(event.target.checked)} disabled={readOnly || saving || !!category?.generalWarehouse} />Đặt làm Kho tổng</label>
            <p className={styles.metadata}>Hàng nhập chưa chọn kho sẽ vào Kho tổng. Khi đổi Kho tổng, hàng đã có trong các kho vẫn giữ nguyên.</p>
            <label htmlFor="warehouse-category-description">Mô tả</label>
            <textarea id="warehouse-category-description" className="farmshift-form-control" rows={4} placeholder="Nhập mô tả danh mục kho" value={description} onChange={event => setDescription(event.target.value)} maxLength={1000} readOnly={readOnly} disabled={saving} />
          </>}
        </div>
        <footer className={styles.footer}>
          <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={onClose} disabled={saving}>{readOnly ? 'Đóng' : 'Hủy bỏ'}</button>
          {!readOnly && canEdit && <button type="submit" className={`farmshift-btn ${deleting ? styles.deleteButton : 'farmshift-btn-mint'}`} disabled={saving || needsReplacement} aria-busy={saving}>{saving ? 'Đang xử lý...' : deleting ? 'Xóa danh mục' : 'Lưu danh mục'}</button>}
        </footer>
      </form>
    </section>
  </dialog>;
}

export const WarehouseCategoriesView = () => {
  const { user } = useAuth();
  const { showToast } = useNotification();
  const canEdit = user?.role === 'ROLE_FARM_OWNER';
  const [categories, setCategories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [query, setQuery] = useState('');
  const [areaFilter, setAreaFilter] = useState({ area: '', kind: '' });
  const [modal, setModal] = useState(null);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError('');
    listWarehouseCategories().then(data => { if (!cancelled) setCategories(Array.isArray(data) ? data : []); })
      .catch(error => { if (!cancelled) setError(errorMessage(error)); })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [revision]);

  useRealtimeRefresh(['/warehouse-categories'], () => setRevision(value => value + 1));

  const needle = query.trim().toLocaleLowerCase('vi');
  const safeCategories = Array.isArray(categories) ? sortWarehouseCategories(categories) : [];
  const filtered = filterWarehouses(safeCategories, areaFilter)
    .filter(category => [category.code, category.name, category.description, category.areaName].some(value => value?.toLocaleLowerCase('vi').includes(needle)));
  const pagination = useLocalPagination(filtered, { resetKey: JSON.stringify([needle, areaFilter.area, areaFilter.kind]), loading: loading || !!error });
  const open = (mode, category) => { setModal({ mode, category }); };

  return <div className={`farmshift-card ${styles.card}`}>
    <div className={styles.toolbar}>
      <div className={styles.heading}><span className={styles.headingIcon}><Warehouse size={21} /></span><div><h2>Danh mục kho</h2><p>Mỗi khu nuôi có một kho cám và một kho thuốc, tự tạo khi thêm khu</p></div></div>
      {canEdit && <button type="button" className="farmshift-btn farmshift-btn-mint" onClick={() => open('create')}><Plus size={16} />Thêm danh mục kho</button>}
    </div>
    <div className={styles.searchRow}>
      <div className={styles.search}><Search size={17} /><input aria-label="Tìm danh mục kho" placeholder="Tìm theo mã, tên hoặc mô tả..." value={query} onChange={event => setQuery(event.target.value)} /></div>
      {!loading && !error && <span className={styles.total}>{filtered.length} danh mục</span>}
    </div>
    {!loading && !error && safeCategories.length > 0 && <AreaWarehouseFilter warehouses={safeCategories} value={areaFilter} onChange={setAreaFilter} />}
    {error ? <div role="alert" className={styles.empty}><p>{error}</p><button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setRevision(value => value + 1)}>Thử lại</button></div> :
      <div className="farmshift-table-container" style={{ border: 0 }}>
        <table className={`farmshift-table ${styles.table}`}>
          <thead><tr><th>Mã danh mục</th><th>Tên danh mục</th><th>Khu</th><th>Loại</th><th>Mô tả</th><th>Ngày tạo</th><th>Thao tác</th></tr></thead>
          <tbody>
            {loading ? <tr><td colSpan={7} className={styles.empty} role="status">Đang tải danh mục kho...</td></tr> : filtered.length === 0 ? <tr><td colSpan={7} className={styles.empty}>{query || areaFilter.area || areaFilter.kind ? 'Không tìm thấy danh mục phù hợp.' : 'Chưa có danh mục kho. Thêm danh mục đầu tiên để bắt đầu.'}</td></tr> :
              pagination.items.map(category => <tr key={category.id}>
                <td><span className={styles.code}>{category.code}</span></td><td><strong>{category.name}</strong>{category.generalWarehouse && <span className={styles.generalBadge}>Kho tổng</span>}</td><td>{category.areaName || '—'}</td><td><KindTag kind={category.kind} /></td><td className={styles.description}>{category.description || '—'}</td>
                <td className={styles.date}>{formatDate(category.createdAt)}</td>
                <td><div className={styles.actions}>
                  <button type="button" className={styles.iconButton} onClick={() => open('view', category)} aria-label={`Xem ${category.name}`} title="Xem chi tiết"><Eye size={16} /></button>
                  {canEdit && <><button type="button" className={styles.iconButton} onClick={() => open('edit', category)} aria-label={`Sửa ${category.name}`} title="Chỉnh sửa"><Pencil size={16} /></button>
                    <button type="button" className={`${styles.iconButton} ${styles.danger}`} onClick={() => open('delete', category)} aria-label={`Xóa ${category.name}`} title="Xóa danh mục"><Trash2 size={16} /></button></>}
                </div></td>
              </tr>)}
          </tbody>
        </table>
      </div>}
    {!loading && !error && <CatalogPagination pagination={pagination} label="danh mục kho" />}
    {modal && <CategoryDialog key={`${modal.mode}-${modal.category?.id || 'new'}`} {...modal} categories={safeCategories} canEdit={canEdit} onClose={() => setModal(null)} onSaved={message => { setModal(null); showToast(message, 'success'); setRevision(value => value + 1); }} />}
  </div>;
};
