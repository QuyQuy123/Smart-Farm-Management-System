import { useEffect, useState } from 'react';
import { Dialog } from './FarmAreaDialogs';
import { exportProgramExcel, exportProgramsExcel, listPrograms } from '../../services/farmingProgramService';
import { apiErrorMessage } from './farmAreaOptions';
import styles from './FarmingPrograms.module.css';

export function FarmingProgramExportModal({ onClose, onExported }) {
  const [programs, setPrograms] = useState([]);
  const [loading, setLoading] = useState(true);
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState('');
  const [mode, setMode] = useState('all');
  const [selected, setSelected] = useState([]);
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    let cancelled = false;
    listPrograms().then(rows => {
      if (!cancelled) { setPrograms(Array.isArray(rows) ? rows : []); setLoading(false); }
    }).catch(requestError => {
      if (!cancelled) { setError(apiErrorMessage(requestError)); setLoading(false); }
    });
    return () => { cancelled = true; };
  }, [revision]);
  const chosen = mode === 'all' ? programs : programs.filter(program => selected.includes(program.id));
  const download = async event => {
    event.preventDefault();
    if (busy || loading || !chosen.length) return;
    setBusy(true);
    setError('');
    try {
      const single = chosen.length === 1;
      const blob = single ? await exportProgramExcel(chosen[0].id) : await exportProgramsExcel(chosen.map(program => program.id));
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = single ? `chuong-trinh-nuoi-${chosen[0].code || chosen[0].id}.xlsx` : 'chuong-trinh-nuoi.zip';
      document.body.appendChild(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      onExported(`Đã xuất ${chosen.length} chương trình nuôi.`);
      onClose();
    } catch (requestError) {
      setError(apiErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  };
  return <Dialog title="Xuất Excel chương trình nuôi" labelId="program-export-title" busy={busy} onClose={onClose}>
    <form className={styles.exportForm} onSubmit={download}>
      <p>Mỗi chương trình là một file Excel gồm thông tin chung và các tab: Cám định mức, Lịch uống thuốc, Lịch vắc-xin, Thuốc trộn, Thủ thuật chăm sóc. Khi xuất nhiều chương trình, các file được đóng trong một file ZIP.</p>
      {loading && <p role="status">Đang tải chương trình nuôi...</p>}
      {error && <p role="alert" className={styles.exportError}>{error}</p>}
      {!loading && !programs.length && !error && <p>Chưa có chương trình nuôi để xuất.</p>}
      {!loading && !programs.length && error && <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => { setError(''); setLoading(true); setRevision(value => value + 1); }}>Thử lại</button>}
      {programs.length > 0 && <fieldset className={styles.exportChoices} disabled={busy}>
        <legend>Chọn chương trình cần xuất</legend>
        <label><input type="radio" name="export-mode" checked={mode === 'all'} onChange={() => setMode('all')} /> Tất cả chương trình ({programs.length})</label>
        <label><input type="radio" name="export-mode" checked={mode === 'selected'} onChange={() => setMode('selected')} /> Chọn chương trình cụ thể</label>
        {mode === 'selected' && <div className={styles.exportList}>{programs.map(program => <label key={program.id}>
          <input type="checkbox" checked={selected.includes(program.id)} onChange={event => setSelected(previous => event.target.checked ? [...previous, program.id] : previous.filter(id => id !== program.id))} />
          <span>{program.name}{program.code ? ` · ${program.code}` : ''}</span>
        </label>)}</div>}
      </fieldset>}
      <div className={styles.exportFooter}>
        <button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={busy} onClick={onClose}>Hủy</button>
        <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={busy || loading || !chosen.length}>{busy ? 'Đang xuất...' : `Xuất ${chosen.length} chương trình`}</button>
      </div>
    </form>
  </Dialog>;
}
