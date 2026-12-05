import { forwardRef, useEffect, useImperativeHandle, useState } from 'react';
import { createPortal } from 'react-dom';
import { readMoneyToVietnameseWords } from '../../utils/vietnameseWords';
import { getSalesInvoice } from '../../services/salesCustomerService';
import styles from './SalesInvoiceTemplate.module.css';

function BlankLine({ label, value }) {
  return <div className={styles.line}><span>{label}</span><span className={styles.blank}>{value || ''}</span></div>;
}

export const SalesInvoiceTemplate = forwardRef(function SalesInvoiceTemplate({ orderId, onReady }, ref) {
  const [printing, setPrinting] = useState(false);
  const [data, setData] = useState(null), [error, setError] = useState(''), [revision, setRevision] = useState(0);
  useEffect(() => {
    let cancelled = false;
    setData(null); setError('');
    getSalesInvoice(orderId).then(data => { if (!cancelled) setData(data); })
      .catch(() => { if (!cancelled) setError('Không tải được thông tin hóa đơn. Vui lòng thử lại.'); });
    return () => { cancelled = true; };
  }, [orderId, revision]);
  useEffect(() => { onReady?.(!!data && !error); }, [data, error, onReady]);
  useImperativeHandle(ref, () => ({ print: () => { if (data && !error) setPrinting(true); } }), [data, error]);
  useEffect(() => {
    if (!printing) return;
    const finish = () => setPrinting(false);
    window.addEventListener('afterprint', finish);
    const timer = window.setTimeout(() => {
      try { window.print(); } catch { finish(); }
    }, 0);
    return () => { window.clearTimeout(timer); window.removeEventListener('afterprint', finish); };
  }, [printing]);
  if (error) return <div role="alert">{error}<button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setRevision(value => value + 1)}>Thử lại</button></div>;
  if (!data) return <p role="status">Đang tải thông tin hóa đơn...</p>;
  const seller = data.seller || {}, buyer = data.buyer || {}, order = data.order;
  const number = value => value == null ? '' : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 3 });
  const money = value => value == null ? '' : `${Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 2 })} đ`;
  const items = order?.items?.length ? order.items : order ? [{ ...order, flockName: 'Gà thịt' }] : [];
  const [year, month, day] = (data.createdDate || '').split('-');
  const invoice = <article className={styles.paper} aria-label="Hóa đơn bán hàng">
    <header className={styles.header}>
      <div className={styles.heading}><h2>HÓA ĐƠN BÁN HÀNG</h2><p>Ngày {day || '........'} tháng {month || '........'} năm {year || '........'}</p></div>
      <div className={styles.serial}><BlankLine label="Mẫu số:" /><BlankLine label="Ký hiệu:" /><BlankLine label="Số:" value={order?.code} /></div>
    </header>
    <section className={styles.seller} aria-label="Thông tin đơn vị bán hàng">
      <BlankLine label="Đơn vị bán hàng:" value={seller.name} /><BlankLine label="Mã số thuế:" value={seller.taxCode} /><BlankLine label="Địa chỉ:" value={seller.address} />
      <div className={styles.twoColumns}><BlankLine label="Điện thoại:" value={seller.phone} /><BlankLine label="Fax:" value={seller.fax} /></div>
      <BlankLine label="Số tài khoản:" value={seller.bankAccount} />
    </section>
    <section className={styles.buyer} aria-label="Thông tin người mua hàng">
      <BlankLine label="Họ tên người mua hàng:" value={buyer.name} /><BlankLine label="Mã số thuế:" value={buyer.taxCode} /><BlankLine label="Địa chỉ:" value={buyer.address} />
      <BlankLine label="Hình thức thanh toán:" value={buyer.paymentMethod} />
    </section>
    <table className={styles.items} aria-label="Danh sách hàng hóa">
      <colgroup><col style={{ width: '6%' }} /><col style={{ width: '35%' }} /><col style={{ width: '11%' }} /><col style={{ width: '12%' }} /><col style={{ width: '17%' }} /><col style={{ width: '19%' }} /></colgroup>
      <thead><tr><th>STT</th><th>Tên hàng hóa, dịch vụ</th><th>Đơn vị tính</th><th>Số lượng</th><th>Đơn giá</th><th>Thành tiền</th></tr></thead>
      <tbody>
        {items.map((item, index) => <tr key={index}><td className={styles.center}>{index + 1}</td><td><strong>{item.flockName || 'Gà thịt'}</strong><div className={styles.quantityNote}>Số lượng: {number(item.quantity)} con</div></td><td className={styles.center}>Kg</td><td className={styles.numeric}>{number(item.totalWeight)}</td><td className={styles.numeric}>{money(item.unitPrice)}</td><td className={styles.numeric}>{money(item.totalAmount ?? Math.round(Number(item.totalWeight) * Number(item.unitPrice) * 100) / 100)}</td></tr>)}
        {Array.from({ length: Math.max(0, 10 - items.length) }, (_, index) => <tr key={`blank-${index}`}>{Array.from({ length: 6 }, (_, column) => <td key={column}>&nbsp;</td>)}</tr>)}</tbody>
      <tfoot><tr><td colSpan={5}>Cộng tiền hàng hóa, dịch vụ:</td><td className={styles.numeric}><strong>{money(order?.totalAmount)}</strong></td></tr></tfoot>
    </table>
    <div className={styles.amount}><BlankLine label="Số tiền viết bằng chữ:" value={order?.totalAmount != null ? readMoneyToVietnameseWords(Number(order.totalAmount)) : ''} /></div>
    <div className={styles.paymentSummary} aria-label="Thanh toán hóa đơn">
      <BlankLine label="Đã thanh toán:" value={money(order?.paidAmount)} />
      <BlankLine label="Còn nợ:" value={money(order?.debtAmount)} />
    </div>
    <div className={styles.signatures}><div><strong>Người mua hàng</strong><em>(Ký, ghi rõ họ tên)</em></div><div><strong>Người bán hàng</strong><em>(Ký, đóng dấu, ghi rõ họ tên)</em></div></div>
    <p className={styles.notice}>(Cần kiểm tra, đối chiếu khi lập, giao, nhận hóa đơn)</p>
  </article>;
  return <>{invoice}{printing && createPortal(<div className={styles.printRoot} data-sales-invoice-print aria-hidden="true">{invoice}</div>, document.body)}</>;
});
