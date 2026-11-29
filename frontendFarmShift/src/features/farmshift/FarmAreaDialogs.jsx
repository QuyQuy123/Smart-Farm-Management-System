import { useEffect, useRef, useState } from 'react';
import { AlertCircle, AlertTriangle, X } from 'lucide-react';
import { createBarn, createFarmArea, deleteBarn, deleteFarmArea, updateBarn, updateFarmArea } from '../../services/farmAreaService';
import { listWarehouseCategories } from '../../services/warehouseCategoryService';
import { BIRDS_PER_M2, apiErrorMessage, suggestCapacity, validateBarn } from './farmAreaOptions';
import { QuantityInput } from '../../components/QuantityInput/QuantityInput';
import styles from './AreasView.module.css';

// Validation (400) and duplicate-name (409) responses carry { field: message } in data.
const apiFieldErrors = error => {
  const data = error.response?.data?.data;
  return data && typeof data === 'object' && !Array.isArray(data) ? data : {};
};

export function Dialog({ title, labelId, busy, isDirty = false, onClose, wide, className = '', children }) {
  const dialog = useRef(null);
  useEffect(() => {
    const element = dialog.current;
    const overflow = document.body.style.overflow;
    element.showModal();
    document.body.style.overflow = 'hidden';
    return () => { element.close(); document.body.style.overflow = overflow; };
  }, []);
  return <dialog ref={dialog} className={styles.dialog} aria-labelledby={labelId}
    onCancel={event => { event.preventDefault(); if (!busy && !isDirty) onClose(); }}
    onClick={event => { if (event.target === event.currentTarget && !busy && !isDirty) onClose(); }}>
    <section className={`${styles.modal} ${wide ? styles.modalWide : ''} ${className}`}>
      <header className={styles.modalHeader}>
        <h2 id={labelId}>{title}</h2>
        <button type="button" className={styles.iconButton} onClick={onClose} disabled={busy} aria-label="Đóng"><X size={20} /></button>
      </header>
      {children}
    </section>
  </dialog>;
}

export const FieldError = ({ id, message }) => message ? <p id={id} className={styles.fieldError}>{message}</p> : null;

export function AreaDialog({ area, onClose, onSaved }) {
  const editing = Boolean(area);
  const hasDedicatedWarehouses = area && Array.isArray(area.warehouses) && (
    area.warehouses.length > 1 ||
    (area.warehouses.length === 1 && (!area.warehouses[0].areaId || area.warehouses[0].areaId === area.id))
  );
  const [form, setForm] = useState(() => ({
    name: area?.name || '',
    // Chỉ số theo dõi đã có sẵn cho mọi khu nên không hỏi trong form; giữ giá trị cũ khi sửa, mặc định khi tạo mới.
    environmentMetrics: area?.environmentMetrics || ['HUMIDITY', 'TEMPERATURE'],
    animalMetrics: area?.animalMetrics || ['WEIGHT', 'LOSS'],
    description: area?.description || '',
    warehouseIds: hasDedicatedWarehouses ? area.warehouses.map(warehouse => String(warehouse.id)) : [],
  }));
  const [availableWarehouses, setAvailableWarehouses] = useState([]);
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [dirty, setDirty] = useState(false);
  const set = (key, value) => { setDirty(true); setForm(current => ({ ...current, [key]: value })); setErrors(current => ({ ...current, [key]: undefined })); };

  useEffect(() => {
    let cancelled = false;
    listWarehouseCategories().then(data => {
      if (!cancelled && Array.isArray(data)) setAvailableWarehouses(data);
    }).catch(() => { /* non-critical */ });
    return () => { cancelled = true; };
  }, []);

  const submit = async event => {
    event.preventDefault();
    if (saving) return;
    const name = form.name.trim();
    if (!name) { setErrors({ name: 'Vui lòng nhập tên khu nuôi.' }); return; }
    if (name.length > 150) { setErrors({ name: 'Tên khu nuôi không quá 150 ký tự.' }); return; }
    const place = name.normalize('NFC').replace(/\s+/g, ' ').replace(/^khu\s+/iu, '');
    if (!form.warehouseIds.length && place.length > 140) {
      setErrors({ name: 'Tên khu nuôi quá dài để tạo kho tự động. Phần tên sau chữ Khu không quá 140 ký tự; vui lòng rút ngắn tên hoặc chọn kho có sẵn.' });
      return;
    }
    setSaving(true);
    setError('');
    const payload = {
      ...form,
      name,
      description: form.description.trim(),
      warehouseIds: form.warehouseIds.map(Number),
    };
    try {
      if (editing) await updateFarmArea(area.id, payload);
      else await createFarmArea(payload);
      onSaved(editing ? `Đã cập nhật khu nuôi ${name}.` : `Đã thêm khu nuôi ${name}.`);
    } catch (requestError) {
      const fields = apiFieldErrors(requestError);
      setErrors(fields);
      if (!Object.keys(fields).length) setError(apiErrorMessage(requestError));
      setSaving(false);
    }
  };

  return <Dialog title={editing ? 'Chỉnh sửa khu nuôi' : 'Thêm mới khu nuôi'} labelId="farm-area-dialog-title" busy={saving} isDirty={dirty} onClose={onClose} wide>
    <form onSubmit={submit} noValidate>
      <div className={styles.modalBody}>
        {error && <p role="alert" className={styles.error}><AlertCircle size={16} />{error}</p>}
        <label htmlFor="farm-area-name">Tên khu nuôi <span className={styles.required}>*</span></label>
        <input id="farm-area-name" className={`farmshift-form-control ${errors.name ? styles.invalid : ''}`} value={form.name} maxLength={150}
          placeholder="Ví dụ: Khu Mía Thịt" onChange={event => set('name', event.target.value)} disabled={saving}
          aria-invalid={Boolean(errors.name)} aria-describedby={errors.name ? 'farm-area-name-error' : undefined} autoFocus />
        <FieldError id="farm-area-name-error" message={errors.name} />

        <label>Kho hàng sử dụng</label>
        <div className={styles.warehousePicker} role="group" aria-label="Kho hàng sử dụng">
          <label className={styles.warehouseOption}>
            <input type="checkbox" checked={form.warehouseIds.length === 0}
              onChange={() => set('warehouseIds', [])} disabled={saving} />
            <span><strong>(Mặc định)</strong><small>Tự động tạo kho mới theo khu nuôi</small></span>
          </label>
          {availableWarehouses.map(wh => {
            const selected = form.warehouseIds.includes(String(wh.id));
            return <label key={wh.id} className={styles.warehouseOption}>
              <input type="checkbox" checked={selected}
                onChange={() => set('warehouseIds', selected ? form.warehouseIds.filter(id => id !== String(wh.id)) : [...form.warehouseIds, String(wh.id)])}
                disabled={saving} />
              <span><strong>{wh.name}</strong></span>
            </label>;
          })}
        </div>
        <small className={styles.fieldHint}>
          {form.warehouseIds.length
            ? `Đã chọn ${form.warehouseIds.length} kho. Khu nuôi này sẽ dùng chung các kho đã chọn.`
            : 'Mặc định tự động tạo kho cám và kho thuốc riêng cho khu nuôi này.'}
        </small>

        <label htmlFor="farm-area-description">Ghi chú</label>
        <textarea id="farm-area-description" className="farmshift-form-control" rows={3} maxLength={1000} value={form.description}
          placeholder="Mô tả hạ tầng, diện tích, hệ thống làm mát..." onChange={event => set('description', event.target.value)} disabled={saving} />
        <FieldError message={errors.description} />
      </div>
      <footer className={styles.footer}>
        <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={onClose} disabled={saving}>Bỏ qua</button>
        <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={saving} aria-busy={saving}>{saving ? 'Đang lưu...' : 'Lưu và đóng lại'}</button>
      </footer>
    </form>
  </Dialog>;
}

export function BarnDialog({ barn, areas, defaultAreaId, onClose, onSaved }) {
  const editing = Boolean(barn);
  const [form, setForm] = useState(() => ({
    areaId: String(barn?.areaId || defaultAreaId || areas[0]?.id || ''),
    name: barn?.name || '',
    capacity: String(barn?.capacity ?? ''),
    areaM2: barn?.areaM2 == null ? '' : String(barn.areaM2),
    description: barn?.description || '',
  }));
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [dirty, setDirty] = useState(false);
  // Capacity follows the area suggestion until the owner types their own number.
  const [capacityAuto, setCapacityAuto] = useState(() => !barn || String(suggestCapacity(barn.areaM2 ?? '')) === String(barn.capacity));
  const set = (key, value) => { setDirty(true); setForm(current => ({ ...current, [key]: value })); setErrors(current => ({ ...current, [key]: undefined })); };
  const setArea = value => {
    setDirty(true);
    const suggested = suggestCapacity(value);
    setForm(current => ({ ...current, areaM2: value, ...(capacityAuto && suggested ? { capacity: String(suggested) } : {}) }));
    setErrors(current => ({ ...current, areaM2: undefined, capacity: undefined }));
  };
  const setCapacity = value => { setCapacityAuto(false); set('capacity', value); };
  const suggested = suggestCapacity(form.areaM2);
  // Tạo chuồng từ trong một khu: khu đã rõ nên không cho chọn lại; màn Tất cả chuồng và khi sửa chuồng vẫn chọn được.
  const fixedArea = !editing && defaultAreaId != null ? areas.find(area => String(area.id) === String(defaultAreaId)) : null;
  const density = suggested && Number(form.capacity) > 0 ? Number(form.capacity) / Number(form.areaM2) : null;
  const capacityHint = suggested == null ? `Nhập diện tích để được gợi ý sức chứa theo mức ${BIRDS_PER_M2} con/m².`
    : <>Gợi ý: {Number(form.areaM2).toLocaleString('vi-VN')} m² × {BIRDS_PER_M2} con/m² = <strong>{suggested.toLocaleString('vi-VN')} con</strong>
      {String(suggested) !== form.capacity && <> · <button type="button" className={styles.inlineLink} onClick={() => { setCapacityAuto(true); set('capacity', String(suggested)); }}>Dùng gợi ý</button></>}
      {density > BIRDS_PER_M2 && <span className={styles.densityWarning}> · Mật độ {density.toLocaleString('vi-VN', { maximumFractionDigits: 1 })} con/m² cao hơn mức khuyến nghị.</span>}</>;

  const submit = async event => {
    event.preventDefault();
    if (saving) return;
    const found = validateBarn(form, barn);
    setErrors(found);
    if (Object.keys(found).length) return;
    setSaving(true);
    setError('');
    const payload = {
      areaId: Number(form.areaId), name: form.name.trim(),
      capacity: Number(form.capacity), areaM2: form.areaM2 === '' ? null : Number(form.areaM2),
      description: form.description.trim(),
    };
    try {
      if (editing) await updateBarn(barn.id, payload);
      else await createBarn(payload);
      onSaved(editing ? `Đã cập nhật chuồng ${payload.name}.` : `Đã thêm chuồng ${payload.name}.`);
    } catch (requestError) {
      const fields = apiFieldErrors(requestError);
      setErrors(fields);
      if (!Object.keys(fields).length) setError(apiErrorMessage(requestError));
      setSaving(false);
    }
  };

  const field = (key, label, input, required, hint) => <div>
    <label htmlFor={`barn-${key}`}>{label} {required && <span className={styles.required}>*</span>}</label>
    {input}
    {hint && !errors[key] && <small id={`barn-${key}-hint`} className={styles.fieldHint}>{hint}</small>}
    <FieldError id={`barn-${key}-error`} message={errors[key]} />
  </div>;
  const inputProps = key => ({
    id: `barn-${key}`, className: `farmshift-form-control ${errors[key] ? styles.invalid : ''}`, value: form[key], disabled: saving,
    onChange: event => set(key, event.target.value), 'aria-invalid': Boolean(errors[key]), 'aria-describedby': errors[key] ? `barn-${key}-error` : undefined,
  });

  return <Dialog title={editing ? 'Chỉnh sửa chuồng' : fixedArea ? `Tạo Chuồng · ${fixedArea.name}` : 'Tạo Chuồng'} labelId="barn-dialog-title" busy={saving} isDirty={dirty} onClose={onClose} wide className={styles.barnModal}>
    <form onSubmit={submit} noValidate>
      <div className={styles.modalBody}>
        {error && <p role="alert" className={styles.error}><AlertCircle size={16} />{error}</p>}
        <div className={styles.formGrid}>
          {!fixedArea && field('areaId', 'Khu nuôi', <select {...inputProps('areaId')}>
            {areas.map(area => <option key={area.id} value={area.id}>{area.name}</option>)}
          </select>, true)}
          {field('name', 'Tên chuồng', <input {...inputProps('name')} maxLength={100} placeholder="Ví dụ: Nhà A1" autoFocus />, true)}
          {field('areaM2', 'Diện tích (m²)', (() => {
            const { className, ...rest } = inputProps('areaM2');
            return <QuantityInput {...rest} inputClassName={className} allowDecimal suffix="m²" onChange={event => setArea(event.target.value)} placeholder="Ví dụ: 1000" />;
          })())}
          {field('capacity', 'Sức chứa tối đa (con)', (() => {
            const { className, ...rest } = inputProps('capacity');
            return <QuantityInput {...rest} inputClassName={className} suffix="con" onChange={event => setCapacity(event.target.value)} placeholder="Ví dụ: 8000" />;
          })(), true, capacityHint)}
        </div>
        <p className={styles.formHint}>{editing
          ? `Đang nuôi ${(barn.currentQuantity || 0).toLocaleString('vi-VN')} con. Số con chỉ thay đổi qua nhập đàn, chuyển đàn, hao hụt và xuất bán.`
          : 'Sức chứa là số con tối đa chuồng được nuôi; mỗi lần nhập đàn sẽ được kiểm tra theo sức chứa này. Chuồng mới ở trạng thái Chưa hoạt động và tự chuyển sang Đang hoạt động khi khai báo lứa nuôi.'}</p>
        <label htmlFor="barn-description">Ghi chú</label>
        <textarea id="barn-description" className="farmshift-form-control" rows={3} maxLength={1000} value={form.description}
          onChange={event => set('description', event.target.value)} disabled={saving} />
        <FieldError message={errors.description} />
      </div>
      <footer className={styles.footer}>
        <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={onClose} disabled={saving}>Bỏ qua</button>
        <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={saving} aria-busy={saving}>{saving ? 'Đang lưu...' : 'Lưu và đóng lại'}</button>
      </footer>
    </form>
  </Dialog>;
}

export function DeleteDialog({ kind, item, onClose, onDeleted }) {
  const isArea = kind === 'area';
  // Business rules: an area with barns, or a barn holding animals, cannot be deleted.
  const blocker = isArea
    ? item.barnCount > 0 && `Khu nuôi đang có ${item.barnCount} chuồng. Hãy xóa hoặc chuyển các chuồng sang khu khác trước khi xóa khu nuôi.`
    : item.currentQuantity > 0 && `Chuồng đang nuôi ${item.currentQuantity.toLocaleString('vi-VN')} con. Hãy xuất bán hoặc chuyển hết vật nuôi trước khi xóa chuồng.`;
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const label = isArea ? 'khu nuôi' : 'chuồng';

  const confirm = async () => {
    setBusy(true);
    setError('');
    try {
      if (isArea) await deleteFarmArea(item.id);
      else await deleteBarn(item.id);
      onDeleted(`Đã xóa ${label} ${item.name}.`);
    } catch (requestError) { setError(apiErrorMessage(requestError)); setBusy(false); }
  };

  return <Dialog title={`Xóa ${label}`} labelId="farm-delete-title" busy={busy} onClose={onClose}>
    <div className={styles.modalBody}>
      {error && <p role="alert" className={styles.error}><AlertCircle size={16} />{error}</p>}
      {blocker ? <p className={styles.warning}><AlertTriangle size={16} />{blocker}</p>
        : <p>Bạn chắc chắn muốn xóa {label} <strong>{item.name}</strong>? Thao tác này không thể hoàn tác.</p>}
    </div>
    <footer className={styles.footer}>
      <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={onClose} disabled={busy}>{blocker ? 'Đóng' : 'Hủy bỏ'}</button>
      {!blocker && <button type="button" className={`farmshift-btn ${styles.deleteButton}`} onClick={confirm} disabled={busy} aria-busy={busy}>{busy ? 'Đang xóa...' : `Xóa ${label}`}</button>}
    </footer>
  </Dialog>;
}
