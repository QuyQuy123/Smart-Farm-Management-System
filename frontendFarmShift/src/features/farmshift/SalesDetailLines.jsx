import { remainingForSalesLine } from '../../utils/salesLines';
import { Plus, Trash2 } from 'lucide-react';
import { QuantityInput } from '../../components/QuantityInput/QuantityInput';
import { CurrencyInput } from '../../components/CurrencyInput/CurrencyInput';
import styles from './SalesView.module.css';

export function SalesDetailLines({ lines, flocks, totalStock, stockKnown, disabled, showGender, onChange, onAdd, onRemove, reviewClass = () => '' }) {
  const money = value => `${Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 2 })} đ`;
  return <section className={`${styles.salesLines} ${styles.fullField}`} aria-label="Chi tiết xuất bán">
    <div className={styles.salesLinesHeading}><strong>Chi tiết xuất bán</strong>
      <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={disabled || lines.length >= 100} onClick={onAdd}><Plus size={16} /> Thêm dòng xuất bán</button>
    </div>
    {lines.map((line, index) => {
      const id = `sale-line-${index}`;
      const singleGender = line.ocrGender === 'MALE' || line.ocrGender === 'FEMALE';
      const max = stockKnown ? (flocks.length ? remainingForSalesLine(flocks, lines, index)
        : singleGender && !line.flockId ? undefined : Math.max(0, totalStock - lines.reduce((sum, other, i) => sum + (i === index ? 0 : Number(other.quantity || 0)), 0))) : undefined;
      const average = Number(line.quantity) > 0 ? Number(line.totalWeight) / Number(line.quantity) : 0;
      const genderLabel = line.ocrGender === 'MALE' ? 'Trống' : 'Mái';
      return <div key={index} className={styles.salesLine} role="group" aria-label={`Dòng xuất bán ${index + 1}`}>
        <div className={styles.salesLineGrid}>
          <div className="farmshift-form-group"><label className="farmshift-form-label" htmlFor={`${id}-flock`}>Đàn xuất bán</label>
            <select id={`${id}-flock`} className="farmshift-form-control" value={line.flockId || ''} disabled={disabled}
              onChange={event => onChange(index, { flockId: event.target.value })}>
              <option value="">{singleGender ? `Các đàn ${genderLabel.toLowerCase()} trong lứa (tự phân bổ)` : 'Cả lứa (tự phân bổ qua các đàn)'}</option>
              {flocks.map(flock => <option key={flock.id} value={flock.id}>{flock.name} · {flock.code} (Còn {Number(flock.quantity).toLocaleString('vi-VN')} con)</option>)}
            </select>
            {singleGender && <p className={styles.ocrLineLabel}><strong>{genderLabel}</strong>{line.ocrCodes?.length > 0 ? ` · Từ lượt cân ${line.ocrCodes.join(', ')}` : ''}</p>}
          </div>
          <div className={`farmshift-form-group ${reviewClass('quantity')}`}><label className="farmshift-form-label" htmlFor={`${id}-quantity`}>Số con xuất <span className={styles.required}>*</span></label>
            <QuantityInput id={`${id}-quantity`} required min={1} suffix="con" max={max} showMaxButton={max > 0} disabled={disabled}
              placeholder="VD: 1000" inputClassName="farmshift-form-control" value={line.quantity} onChange={event => onChange(index, { quantity: event.target.value,
                ...(singleGender ? { maleQuantity: line.ocrGender === 'MALE' ? event.target.value : '0', femaleQuantity: line.ocrGender === 'FEMALE' ? event.target.value : '0' } : {}) })} />
          </div>
          <div className={`farmshift-form-group ${reviewClass('totalWeight')}`}><label className="farmshift-form-label" htmlFor={`${id}-weight`}>Tổng khối lượng (kg) <span className={styles.required}>*</span></label>
            <QuantityInput id={`${id}-weight`} required min={0.001} allowDecimal suffix="kg" disabled={disabled} placeholder="VD: 2150"
              warning={line.ocrNeedsWeight && !line.totalWeight ? 'Chưa đọc được kg riêng của dòng này. Vui lòng đối chiếu phiếu và nhập khối lượng.' : average > 6 ? `Trọng lượng bình quân cao bất thường (${average.toLocaleString('vi-VN', { maximumFractionDigits: 2 })} kg/con). Vui lòng kiểm tra lại.` : ''}
              inputClassName="farmshift-form-control" value={line.totalWeight} onChange={event => onChange(index, { totalWeight: event.target.value })} />
          </div>
          <div className={`farmshift-form-group ${reviewClass('unitPrice')}`}><label className="farmshift-form-label" htmlFor={`${id}-price`}>Đơn giá (đ/kg) <span className={styles.required}>*</span></label>
            <CurrencyInput id={`${id}-price`} required suffix="đ/kg" showWords={false} pattern="[1-9][0-9.]*" title="Nhập đơn giá lớn hơn 0" disabled={disabled}
              placeholder="VD: 78.000" inputClassName="farmshift-form-control" value={line.unitPrice} onChange={event => onChange(index, { unitPrice: event.target.value })} />
          </div>
          <div className="farmshift-form-group"><span className="farmshift-form-label">Thành tiền</span><output className={styles.salesLineAmount}>{money(Math.round(Number(line.totalWeight || 0) * Number(line.unitPrice || 0) * 100) / 100)}</output></div>
          <button type="button" className={styles.removeSalesLine} aria-label={`Xóa dòng xuất bán ${index + 1}`} disabled={disabled || lines.length === 1} onClick={() => onRemove(index)}><Trash2 size={17} /></button>
        </div>

      </div>;
    })}
    <p className={styles.hint}>{showGender ? 'Mỗi dòng là một loại đàn xuất bán. Kiểm tra số con và kg của từng dòng; chưa rõ phân loại thì chọn đàn cụ thể. Không tự lấy bù từ đàn xô.' : 'Chọn đàn và nhập số con, khối lượng, đơn giá cho từng dòng. Có thể lưu không cần phiếu cân.'}</p>
  </section>;
}
