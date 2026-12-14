import { useEffect, useState } from 'react';
import { listWarehouseCategories } from '../../services/warehouseCategoryService';
import { getSystemMessage } from '../../constants/systemMessages';
import { dataCache } from '../../services/dataCache';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';

export function PurchaseWarehouseSelect({ label, value, onChange, disabled, required = false, onReady }) {
  const [warehouses, setWarehouses] = useState(() => dataCache.peekStale('/warehouse-categories') || []);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);
  const generalWarehouse = warehouses.find(warehouse => warehouse.generalWarehouse);
  useEffect(() => {
    if (!loading && !error && !value && generalWarehouse) {
      onChange(String(generalWarehouse.id));
    }
  }, [loading, error, value, generalWarehouse, onChange]);
  useRealtimeRefresh(['/warehouse-categories'], () => { setLoading(true); setRevision(value => value + 1); });
  useEffect(() => { onReady?.(!loading && !error && warehouses.some(warehouse => value ? String(warehouse.id) === String(value) : warehouse.generalWarehouse)); }, [loading, error, warehouses, value, onReady]);
  useEffect(() => {
    let active = true;
    listWarehouseCategories().then(rows => { if (active) { setWarehouses(rows); setError(''); } })
      .catch(() => { if (active) { setWarehouses([]); setError(`${getSystemMessage('MSG04')} Không tải được kho nhận hàng.`); } })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [revision]);
  return <div className="farmshift-form-group">
    <label>{label}{required ? ' *' : ''}
      <select className="farmshift-form-control" aria-label={label} value={loading || error ? '' : value || (generalWarehouse ? String(generalWarehouse.id) : '')}
        required={required} disabled={disabled || loading || !!error} onChange={event => onChange(event.target.value)}>
        {(loading || error || (!value && !generalWarehouse)) && <option value="" disabled>{loading ? 'Đang tải kho...' : 'Chọn kho nhận hàng'}</option>}
        {warehouses.map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.name}</option>)}
      </select>
    </label>
    {error && <p role="alert">{error} <button type="button" disabled={disabled} onClick={() => { setLoading(true); setRevision(value => value + 1); }}>Thử lại</button></p>}
    {!loading && !error && warehouses.length === 0 && <p>Chưa có kho nhận hàng. Vui lòng tạo kho trong Kho hàng hóa.</p>}
  </div>;
}
