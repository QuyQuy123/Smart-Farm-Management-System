import { remainingForSalesLine, salesGroups, salesLineGender, salesGenderLabel } from '../../utils/salesLines';
import { Plus, Trash2 } from 'lucide-react';
import { QuantityInput } from '../../components/QuantityInput/QuantityInput';
import { CurrencyInput } from '../../components/CurrencyInput/CurrencyInput';
import styles from './SalesView.module.css';

export function SalesDetailLines({ lines, flocks, totalStock, stockKnown, disabled, lockSelection = false, showGender, validationMessage = '', onChange, onAdd, onRemove, reviewClass = () => '' }) {
  const groups = salesGroups(flocks);
  const money = value => `${Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 2 })} đ`;
  return <section className={`${styles.salesLines} ${styles.fullField}`} aria-label="Chi tiết xuất bán">
    <div className={styles.salesLinesHeading}><div><strong>Chi tiết xuất bán</strong>{validationMessage && <p role="alert" className={styles.salesLinesValidation}>{validationMessage}</p>}</div>
      {!lockSelection && <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={disabled || lines.length >= 100} onClick={onAdd}><Plus size={16} /> Thêm dòng xuất bán</button>}
    </div>
    {lockSelection && <p className={styles.salesEditWarning}>* Lưu ý: Thay đổi số con xuất sẽ cập nhật số con còn lại trong chuồng. Thay đổi khối lượng hoặc đơn giá sẽ tính lại tiền hóa đơn và công nợ. Vui lòng kiểm tra kỹ trước khi lưu.</p>}
    {lines.map((line, index) => {
      const id = `sale-line-${index}`;
      const selectedGender = salesLineGender(line);
      const countGender = line.ocrGender || selectedGender;
      const singleGender = countGender === 'MALE' || countGender === 'FEMALE';
      const max = groups.length > 1 && !selectedGender && !line.flockId ? undefined : stockKnown ? (flocks.length ? remainingForSalesLine(flocks, lines, index)
        : singleGender && !line.flockId ? undefined : Math.max(0, totalStock - lines.reduce((sum, other, i) => sum + (i === index ? 0 : Number(other.quantity || 0)), 0))) : undefined;
      const average = Number(line.quantity) > 0 ? Number(line.totalWeight) / Number(line.quantity) : 0;
      const genderLabel = salesGenderLabel(line.ocrGender || selectedGender);
      const selection = line.flockId || (selectedGender ? `gender:${selectedGender}` : groups.length === 1 && !showGender ? `gender:${groups[0].gender}` : '');
      const selectedFlock = flocks.find(flock => String(flock.id) === String(line.flockId));
      const fixedFlockLabel = selectedFlock
        ? `${salesGenderLabel(selectedFlock.gender)} · ${selectedFlock.name} · ${selectedFlock.code}`
        : line.flockName || (selectedGender ? salesGenderLabel(selectedGender) : 'Cả lứa (tự phân bổ qua các đàn)');
      return <div key={index} className={styles.salesLine} role="group" aria-label={`Dòng xuất bán ${index + 1}`}>
        <div className={styles.salesLineGrid}>
          <div className="farmshift-form-group"><label className="farmshift-form-label" htmlFor={`${id}-flock`}>Đàn xuất bán</label>
            {lockSelection ? <input id={`${id}-flock`} className="farmshift-form-control" readOnly value={fixedFlockLabel} title={fixedFlockLabel} /> : <select id={`${id}-flock`} className="farmshift-form-control" value={selection} disabled={disabled}
              onChange={event => {
                const gender = event.target.value.startsWith('gender:') ? event.target.value.slice(7) : '';
                onChange(index, { flockId: gender ? '' : event.target.value, gender,
                  ...(!line.ocrGender ? {
                    maleQuantity: gender === 'MALE' ? line.quantity : gender === 'FEMALE' ? '0' : '',
                    femaleQuantity: gender === 'FEMALE' ? line.quantity : gender === 'MALE' ? '0' : '',
                  } : {}),
                });
              }}>
              <option value="">{flocks.length ? 'Chọn loại đàn xuất bán' : 'Cả lứa (tự phân bổ qua các đàn)'}</option>
              {groups.map(group => <option key={group.gender} value={`gender:${group.gender}`}>
                {groups.length === 1 ? `Cả lứa · ${salesGenderLabel(group.gender)}` : salesGenderLabel(group.gender)} (Còn {group.quantity.toLocaleString('vi-VN')} con)
              </option>)}
              {line.flockId && flocks.filter(flock => String(flock.id) === String(line.flockId)).map(flock => <option key={flock.id} value={flock.id}>
                {salesGenderLabel(flock.gender)} · {flock.name} · {flock.code} (Còn {Number(flock.quantity).toLocaleString('vi-VN')} con)
              </option>)}
            </select>}
            {singleGender && <p className={styles.ocrLineLabel}><strong>{genderLabel}</strong>{line.ocrCodes?.length > 0 ? ` · Từ lượt cân ${line.ocrCodes.join(', ')}` : ''}</p>}
          </div>
          <div className={`farmshift-form-group ${reviewClass('quantity')}`}><label className="farmshift-form-label" htmlFor={`${id}-quantity`}>Số con xuất <span className={styles.required}>*</span></label>
            <QuantityInput id={`${id}-quantity`} className={styles.salesLineQuantity} required min={1} suffix="con" max={max} showMaxButton={!lockSelection && max > 0} disabled={disabled}
              placeholder="VD: 1000" inputClassName="farmshift-form-control" value={line.quantity} onChange={event => onChange(index, { quantity: event.target.value,
                ...(singleGender ? { maleQuantity: countGender === 'MALE' ? event.target.value : '0', femaleQuantity: countGender === 'FEMALE' ? event.target.value : '0' } : {}) })} />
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
          {!lockSelection && <button type="button" className={styles.removeSalesLine} aria-label={`Xóa dòng xuất bán ${index + 1}`} disabled={disabled || lines.length === 1} onClick={() => onRemove(index)}><Trash2 size={17} /></button>}
        </div>

      </div>;
    })}
    <p className={styles.hint}>{showGender ? 'Mỗi dòng là một loại đàn xuất bán. Kiểm tra số con và kg của từng dòng; chưa rõ phân loại thì chọn rõ Trống, Mái hoặc Xô. Không tự lấy bù từ đàn xô.' : 'Các đàn cùng loại được cộng số con để xuất chung. Lứa có nhiều loại thì chọn riêng Trống, Mái hoặc Xô cho từng dòng.'}</p>
  </section>;
}
