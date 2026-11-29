import styles from './SalesView.module.css';

const number = value => value == null ? '—' : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 3 });

export function WeightSlipDetails({ draft }) {
  if (!draft) return null;
  return <section className={`${styles.weighingReview} ${styles.fullField}`} aria-label="Chi tiết lượt cân OCR">
    <h4>Đối chiếu các lượt cân</h4>
    <p>Cân thực tế là khối lượng sau trừ bì. Số trống và số mái nằm trong tổng số con.</p>
    {draft.weighings?.length > 0 ? <div className={styles.weighingTable}>
      <table>
        <thead><tr><th>Mã cân / Bì (kg)</th><th>Số lồng</th><th>Cân cả lồng (kg)</th><th>Cân thực tế (kg)</th><th>Số con</th><th>Trống</th><th>Mái</th></tr></thead>
        <tbody>{draft.weighings.map((row, index) => <tr key={`${row.code ?? '?'}-${index}`} className={row.reviewFields?.length ? styles.weighingNeedsReview : undefined}>
          <td>{row.code ?? '—'} / {number(row.tareWeight)}{row.reviewFields?.length > 0 && <small>Cần đối chiếu</small>}</td>
          <td>{number(row.cages)}</td><td>{number(row.grossWeight)}</td><td>{number(row.netWeight)}</td>
          <td>{number(row.quantity)}</td><td>{number(row.maleQuantity)}</td><td>{number(row.femaleQuantity)}</td>
        </tr>)}</tbody>
      </table>
    </div> : <p>Chưa đọc được lượt cân chi tiết. Vui lòng đối chiếu số tổng trên phiếu gốc.</p>}
    <dl className={styles.weighingTotals}>
      {[["Số lồng", draft.totalCages], ["Cân cả bì (kg)", draft.totalGrossWeight], ["Trọng lượng bì (kg)", draft.totalTareWeight],
        ["Cân thực tế (kg)", draft.totalWeight], ["Số con", draft.quantity], ["Trống", draft.maleQuantity], ["Mái", draft.femaleQuantity]]
        .map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{number(value)}</dd></div>)}
    </dl>
  </section>;
}
