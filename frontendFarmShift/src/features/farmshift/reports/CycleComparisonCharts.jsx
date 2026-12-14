import { useMemo, useState } from 'react';
import { FcrComparisonChart, HarvestRevenueChart } from './ReportCharts';
import { fmtNum } from './reportUtils';
import styles from '../ReportsView.module.css';

const cycleKey = row => String(row.cycleId ?? JSON.stringify([row.areaName, row.barnName, row.cycleCode]));
export function CycleComparisonCharts({ cycles: growthCycles = [], harvestCycles = [] }) {
  const cycles = useMemo(() => {
    const byId = new Map();
    for (const row of [...growthCycles, ...harvestCycles]) byId.set(cycleKey(row), { ...byId.get(cycleKey(row)), ...row });
    return [...byId.values()];
  }, [growthCycles, harvestCycles]);
  const [mode, setMode] = useState('browse');
  const [area, setArea] = useState('');
  const [barn, setBarn] = useState('');
  const [first, setFirst] = useState('');
  const [second, setSecond] = useState('');
  const barnKey = row => JSON.stringify([row.areaName || '', row.barnName || '']);
  const hasFcr = row => row.fcr !== null && row.fcr !== undefined && row.fcr !== '' && Number.isFinite(Number(row.fcr)) && Number(row.fcr) >= 0;
  const label = row => `${row.cycleCode} · ${row.barnName} · ${row.areaName || 'Chưa có khu'}`;
  const areas = [...new Set(cycles.map(row => row.areaName).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'vi'));
  const activeArea = areas.includes(area) ? area : '';
  const barns = [...new Map(cycles.filter(row => !activeArea || row.areaName === activeArea).map(row => [barnKey(row), row])).values()];
  const activeBarn = barns.some(row => barnKey(row) === barn) ? barn : '';
  const scoped = cycles.filter(row => (!activeArea || row.areaName === activeArea) && (!activeBarn || barnKey(row) === activeBarn));
  const selectedFirst = cycles.find(row => cycleKey(row) === first);
  const selectedSecond = cycles.find(row => cycleKey(row) === second);
  const rows = mode === 'compare'
    ? selectedFirst && selectedSecond && first !== second ? [selectedFirst, selectedSecond] : []
    : scoped;
  const growthById = new Map(growthCycles.map(row => [cycleKey(row), row]));
  const harvestById = new Map(harvestCycles.map(row => [cycleKey(row), row]));
  const fcrRows = rows.map(row => growthById.get(cycleKey(row))).filter(row => row && hasFcr(row));
  const harvestRows = rows.map(row => harvestById.get(cycleKey(row))).filter(Boolean);
  const chartKey = JSON.stringify([mode, activeArea, activeBarn, first, second]);
  return <section aria-label="So sánh FCR và thu hoạch" className={styles.stack}>
    <div className={styles.chartCard}>
      <h3 className={styles.chartTitle}>Bộ lọc so sánh lứa nuôi</h3>
      <div className={styles.fcrControls}>
        <label>Chế độ hiển thị<select aria-label="Chế độ so sánh lứa nuôi" value={mode} onChange={event => { setMode(event.target.value); }}>
          <option value="browse">Theo khu nuôi / chuồng</option><option value="compare">So sánh 2 lứa bất kỳ</option>
        </select></label>
        <p className={styles.fcrScopeNote}>Dữ liệu trong khoảng thời gian báo cáo. Bộ lọc dùng chung cho FCR và doanh thu, sản lượng thu hoạch.</p>
        {mode === 'browse' ? <>
          <label>Khu nuôi<select aria-label="Khu nuôi so sánh" value={activeArea} onChange={event => { setArea(event.target.value); setBarn(''); }}>
            <option value="">Tất cả khu nuôi</option>{areas.map(name => <option key={name} value={name}>{name}</option>)}
          </select></label>
          <label>Chuồng nuôi<select aria-label="Chuồng nuôi so sánh" value={activeBarn} onChange={event => { setBarn(event.target.value); }}>
            <option value="">Tất cả chuồng</option>{barns.map(row => <option key={barnKey(row)} value={barnKey(row)}>{row.barnName} · {row.areaName || 'Chưa có khu'}</option>)}
          </select></label>
        </> : <>
          {[{ text: 'Lứa thứ nhất', value: selectedFirst ? first : '', other: second, update: setFirst }, { text: 'Lứa thứ hai', value: selectedSecond ? second : '', other: first, update: setSecond }].map(field =>
            <label key={field.text}>{field.text}<select aria-label={`${field.text} so sánh`} value={field.value} onChange={event => { field.update(event.target.value); }}>
              <option value="">Chọn lứa nuôi</option>{cycles.map(row => <option key={cycleKey(row)} value={cycleKey(row)} disabled={cycleKey(row) === field.other}>{label(row)}{hasFcr(row) ? ` · FCR ${fmtNum(row.fcr, 2)}` : ' · Chưa có FCR'}</option>)}
            </select></label>)}
        </>}
      </div>
      <p className={styles.fcrScopeNote} aria-live="polite">{mode === 'compare'
        ? rows.length === 2 ? `Đang so sánh 2 lứa${fcrRows.length === 2 ? ` · Chênh lệch FCR: ${fmtNum(Math.abs(Number(fcrRows[0].fcr) - Number(fcrRows[1].fcr)), 2)}` : ''}` : 'Chọn 2 lứa khác nhau ở bất kỳ khu / chuồng nào để so sánh.'
        : `${fcrRows.length}/${rows.length} lứa có dữ liệu FCR · ${harvestRows.length} lứa có ghi nhận thu hoạch`}</p>
      <p className={styles.fcrScopeNote}>Mỗi biểu đồ chỉ vẽ các lứa có dữ liệu tương ứng; lứa chưa có thu hoạch không được tính là doanh thu bằng 0.</p>
    </div>
    <div className={`${styles.analyticsGridEqual} ${styles.comparisonChartsGrid}`}>
      <FcrComparisonChart key={`fcr:${chartKey}`} cycles={fcrRows} />
      <HarvestRevenueChart key={`harvest:${chartKey}`} rows={harvestRows} />
    </div>
  </section>;
}
