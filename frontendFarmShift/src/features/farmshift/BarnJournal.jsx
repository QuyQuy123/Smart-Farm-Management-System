import { useEffect, useMemo, useState } from 'react';
import { ArrowLeft, Camera, ChevronRight, HeartCrack, History, Scale, TrendingDown, TrendingUp, Warehouse, X } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import { getFarmDailyPlan } from '../../services/dailyPlanService';
import { addWeightSample, getCycle, recordLoss } from '../../services/cycleService';
import { fileService } from '../../services/fileService';
import { apiErrorMessage, formatAmount, formatDay, todayIso } from './farmAreaOptions';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';
import { ResponsiveDataTable } from '../../components/common/ResponsiveDataTable';
import { QuantityInput } from '../../components/QuantityInput/QuantityInput';
import styles from './BarnJournal.module.css';

/** Nguyên nhân hay gặp, bấm để ghi nhanh vào ghi chú. */
const LOSS_CAUSES = ['Bệnh', 'Đè / ngạt', 'Nóng', 'Cắn mổ', 'Yếu, còi', 'Không rõ'];
const LOSS_TYPES = [{ value: 'DEATH', label: 'Chết' }, { value: 'CULL', label: 'Loại thải' }];
const MODES = [{ value: 'loss', label: 'Hao hụt (chết / loại thải)', icon: HeartCrack }, { value: 'weight', label: 'Cân mẫu', icon: Scale }];
/** Nhắc cân lại khi lần cân gần nhất đã quá số ngày này. */
const WEIGH_EVERY_DAYS = 7;
const DEFAULT_SAMPLE_SIZE = 30;
const MAX_PHOTOS = 3;
const MAX_PHOTO_BYTES = 5 * 1024 * 1024;

const num = value => Number(value || 0).toLocaleString('vi-VN');
const daysBetween = (from, to) => Math.round((new Date(`${to}T00:00:00`) - new Date(`${from}T00:00:00`)) / 86400000);
const grams = kg => `${Math.round(Number(kg) * 1000).toLocaleString('vi-VN')} g`;
const positiveNumber = value => {
  const parsed = Number(String(value).replace(',', '.'));
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
};

/** Lần cân mẫu, mới nhất trước, kèm mức tăng so với lần cân liền trước. */
const weighings = samples => {
  const sorted = [...(samples || [])].sort((a, b) => b.date.localeCompare(a.date) || b.id - a.id);
  return sorted.map((sample, index) => {
    const previous = sorted[index + 1];
    const days = previous ? daysBetween(previous.date, sample.date) : 0;
    const gainKg = previous ? Number(sample.quantity) - Number(previous.quantity) : null;
    return { ...sample, gainKg, dailyGainG: previous && days > 0 ? (gainKg * 1000) / days : null };
  });
};

/** Chuồng đang nuôi; công nhân chỉ nhận về chuồng mình được phân công. */
const loadBarns = async () => {
  const plans = await getFarmDailyPlan(todayIso());
  return (Array.isArray(plans) ? plans : []).map(plan => ({ barnId: plan.barnId, name: plan.barnName, areaName: plan.areaName,
    cycleId: plan.cycleId, headcount: plan.headcount, ageDays: plan.flocks?.[0]?.ageDays ?? null }));
};

/** Thẻ chuồng gọn: tên, khu, số con, ngày tuổi. Bấm để ghi nhật ký chuồng đó. */
function BarnCards({ barns, onOpen }) {
  return <div className={styles.grid}>
    {barns.map(barn => <button key={barn.cycleId} type="button" className={styles.card} onClick={() => onOpen(barn.cycleId)}
      aria-label={`Ghi nhật ký ${barn.name}`}>
      <span className={styles.cardIcon}><Warehouse size={20} /></span>
      <span className={styles.cardName}>
        <strong>{barn.name}</strong>
        <small>{barn.areaName}</small>
      </span>
      <ChevronRight size={18} className={styles.chevron} />
      <span className={styles.cardCount}>
        <strong>{num(barn.headcount)}</strong> con
        {barn.ageDays != null && <small>{barn.ageDays} ngày tuổi</small>}
      </span>
    </button>)}
  </div>;
}

/** Số liệu chính của chuồng sau mỗi lần ghi. */
function BarnKpis({ metrics, latest }) {
  return <div className={styles.kpis}>
    <div><span>Số con hiện tại</span><strong>{num(metrics.currentQuantity)}</strong><small>Nhập {num(metrics.totalIn)} con</small></div>
    <div><span>Chết cộng dồn</span><strong>{num(metrics.deaths)}</strong>
      <small>Tỷ lệ hao hụt {metrics.lossRate != null ? `${formatAmount(metrics.lossRate)}%` : '—'}</small></div>
    <div><span>Loại thải</span><strong>{num(metrics.culls)}</strong><small>con</small></div>
    <div><span>Cân nặng TB</span><strong>{metrics.avgWeightKg != null ? `${formatAmount(metrics.avgWeightKg)} kg` : '—'}</strong>
      <small>{latest ? `Cân ngày ${formatDay(latest.date)}` : 'Chưa cân mẫu'}</small></div>
  </div>;
}

const readAsDataUrl = file => new Promise((resolve, reject) => {
  const reader = new FileReader();
  reader.onload = () => resolve(reader.result);
  reader.onerror = () => reject(reader.error);
  reader.readAsDataURL(file);
});

/** Chọn tối đa 3 ảnh (con chết, bệnh tích...) kèm xem trước; ảnh chỉ được tải lên khi bấm ghi. */
function PhotoPicker({ photos, onChange, disabled }) {
  const { showToast } = useNotification();
  const add = async event => {
    const files = [...event.target.files];
    event.target.value = '';
    const images = files.filter(file => file.type.startsWith('image/') && file.size <= MAX_PHOTO_BYTES);
    if (images.length < files.length) showToast('Chỉ nhận ảnh, mỗi ảnh không quá 5MB.', 'error');
    const room = MAX_PHOTOS - photos.length;
    if (images.length > room) showToast(`Đính kèm tối đa ${MAX_PHOTOS} ảnh.`, 'error');
    const picked = images.slice(0, Math.max(room, 0));
    if (picked.length) onChange([...photos, ...await Promise.all(picked.map(async file => ({ file, preview: await readAsDataUrl(file) })))]);
  };
  const remove = index => onChange(photos.filter((_, i) => i !== index));

  return <div className={styles.photos}>
    <span className="farmshift-form-label">Ảnh đính kèm <small>(không bắt buộc, tối đa {MAX_PHOTOS} ảnh)</small></span>
    <div>
      {photos.map((photo, index) => <figure key={`${index}-${photo.file.name}`} className={styles.thumb}>
        <img src={photo.preview} alt={`Ảnh ${index + 1}`} />
        <button type="button" aria-label={`Bỏ ảnh ${index + 1}`} onClick={() => remove(index)} disabled={disabled}><X size={14} /></button>
      </figure>)}
      {photos.length < MAX_PHOTOS && <label className={styles.addPhoto}>
        <Camera size={20} /><span>Thêm ảnh</span>
        <input type="file" accept="image/png,image/jpeg,image/gif" multiple capture="environment" onChange={add} disabled={disabled}
          aria-label="Thêm ảnh đính kèm" />
      </label>}
    </div>
  </div>;
}

function LossForm({ detail, barnName, onSaved }) {
  const { showToast } = useNotification();
  const flocks = detail.flocks.filter(flock => flock.status === 'ACTIVE' && flock.quantity > 0);
  const [form, setForm] = useState({ flockId: flocks[0]?.id || '', type: 'DEATH', date: todayIso(), quantity: '', causes: [], note: '' });
  const [photos, setPhotos] = useState([]);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState('');
  const flock = flocks.find(item => item.id === Number(form.flockId));
  const set = (key, value) => { setForm(current => ({ ...current, [key]: value })); setErrors(current => ({ ...current, [key]: undefined })); };
  const toggleCause = cause => set('causes', form.causes.includes(cause) ? form.causes.filter(item => item !== cause) : [...form.causes, cause]);

  const submit = async event => {
    event.preventDefault();
    const quantity = Number(form.quantity);
    const next = {};
    if (!flock) next.flockId = 'Chọn đàn có con chết / loại thải.';
    if (!form.date) next.date = 'Chọn ngày ghi nhận.';
    else if (form.date > todayIso()) next.date = 'Không ghi trước cho ngày mai.';
    if (!Number.isInteger(quantity) || quantity < 1) next.quantity = 'Nhập số con là số nguyên lớn hơn 0.';
    else if (flock && quantity > flock.quantity) next.quantity = `Đàn chỉ còn ${num(flock.quantity)} con.`;
    setErrors(next);
    if (Object.keys(next).length) return;
    const note = [form.causes.join(', '), form.note.trim()].filter(Boolean).join(' — ');
    try {
      setSaving(photos.length ? 'Đang tải ảnh...' : 'Đang ghi...');
      const photoUrls = [];
      for (const photo of photos) photoUrls.push(await fileService.uploadFile(photo.file, 'losses'));
      setSaving('Đang ghi...');
      await recordLoss(flock.id, { type: form.type, movementDate: form.date, quantity, note: note || null, photoUrls });
      showToast(`Đã ghi ${num(quantity)} con ${form.type === 'DEATH' ? 'chết' : 'loại thải'} ở ${barnName}. Đã trừ vào số con của chuồng.`, 'success');
      setForm(current => ({ ...current, quantity: '', causes: [], note: '' }));
      setPhotos([]);
      onSaved();
    } catch (error) {
      showToast(apiErrorMessage(error), 'error');
    } finally {
      setSaving('');
    }
  };

  if (!flocks.length) return <p className={styles.empty}>Chuồng không còn đàn nào đang nuôi.</p>;
  return <form className={styles.form} onSubmit={submit} noValidate>
    <div className={styles.segment} role="radiogroup" aria-label="Loại ghi nhận">
      {LOSS_TYPES.map(type => <button key={type.value} type="button" role="radio" aria-checked={form.type === type.value}
        className={form.type === type.value ? styles.segmentActive : ''} onClick={() => set('type', type.value)}>{type.label}</button>)}
    </div>
    <div className={styles.fields}>
      <label className="farmshift-form-group">
        <span className="farmshift-form-label">Ngày</span>
        <input className="farmshift-form-control" type="date" max={todayIso()} value={form.date} onChange={event => set('date', event.target.value)} />
        {errors.date && <small className={styles.error}>{errors.date}</small>}
      </label>
      {flocks.length > 1 && <label className="farmshift-form-group">
        <span className="farmshift-form-label">Đàn</span>
        <select className="farmshift-select" value={form.flockId} onChange={event => set('flockId', event.target.value)}>
          {flocks.map(item => <option key={item.id} value={item.id}>{item.code} · {item.name} ({num(item.quantity)} con)</option>)}
        </select>
        {errors.flockId && <small className={styles.error}>{errors.flockId}</small>}
      </label>}
      <label className="farmshift-form-group">
        <span className="farmshift-form-label">Số con</span>
        <QuantityInput
          inputClassName="farmshift-form-control"
          suffix="con"
          placeholder="VD: 5"
          value={form.quantity}
          max={flock?.quantity}
          showMaxButton
          disabled={Boolean(saving)}
          onChange={event => set('quantity', event.target.value)}
          warning={flock && Number(form.quantity) > 0 && Number(form.quantity) <= flock.quantity && Number(form.quantity) > flock.quantity * 0.05
            ? 'Hao hụt vượt quá 5% đàn trong ngày. Vui lòng kiểm tra lại số con.'
            : ''}
        />
        {errors.quantity ? <small className={styles.error}>{errors.quantity}</small>
          : flock && <small className={styles.hint}>Đàn {flock.code} còn {num(flock.quantity)} con</small>}
      </label>
    </div>
    <div className={styles.causes}>
      <span className="farmshift-form-label">Nguyên nhân</span>
      <div>{LOSS_CAUSES.map(cause => <button key={cause} type="button" aria-pressed={form.causes.includes(cause)}
        className={form.causes.includes(cause) ? styles.causeActive : ''} onClick={() => toggleCause(cause)}>{cause}</button>)}</div>
    </div>
    <label className="farmshift-form-group">
      <span className="farmshift-form-label">Ghi chú</span>
      <input className="farmshift-form-control" maxLength={500} placeholder="Triệu chứng, vị trí trong chuồng..." value={form.note}
        onChange={event => set('note', event.target.value)} />
    </label>
    <PhotoPicker photos={photos} onChange={setPhotos} disabled={Boolean(saving)} />
    <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={Boolean(saving)}>{saving || 'Ghi và trừ số con'}</button>
  </form>;
}

/** Cân đại diện một số con, nhập tổng khối lượng; trung bình = tổng ÷ số con cân. */
function WeightForm({ detail, latest, onSaved }) {
  const { showToast } = useNotification();
  const [form, setForm] = useState({ date: todayIso(), sampleSize: String(DEFAULT_SAMPLE_SIZE), totalKg: '', note: '' });
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const set = (key, value) => { setForm(current => ({ ...current, [key]: value })); setErrors(current => ({ ...current, [key]: undefined })); };
  const sampleSize = Number(form.sampleSize);
  const totalKg = positiveNumber(form.totalKg);
  const totalKgInputError = form.totalKg !== ''
    && (!Number.isFinite(Number(form.totalKg)) || Number(form.totalKg) < 0);
  const avg = totalKg && Number.isInteger(sampleSize) && sampleSize > 0 ? Math.round((totalKg / sampleSize) * 1000) / 1000 : null;
  const previous = latest && latest.date <= form.date ? latest : null;
  const gainKg = avg != null && previous ? avg - Number(previous.quantity) : null;
  const gainDays = previous ? daysBetween(previous.date, form.date) : 0;

  const submit = async event => {
    event.preventDefault();
    const next = {};
    if (!form.date) next.date = 'Chọn ngày cân.';
    else if (form.date > todayIso()) next.date = 'Không ghi trước cho ngày mai.';
    if (!Number.isInteger(sampleSize) || sampleSize < 1) next.sampleSize = 'Nhập số con cân là số nguyên lớn hơn 0.';
    if (!totalKg) next.totalKg = 'Nhập tổng khối lượng cân được (kg).';
    else if (avg != null && avg > 500) next.totalKg = 'Trung bình không quá 500 kg/con.';
    setErrors(next);
    if (Object.keys(next).length) return;
    setSaving(true);
    try {
      await addWeightSample(detail.cycle.id, { sampleDate: form.date, avgWeightKg: avg, sampleSize, note: form.note.trim() || null });
      showToast(`Đã ghi cân mẫu: trung bình ${formatAmount(avg)} kg/con.`, 'success');
      setForm(current => ({ ...current, totalKg: '', note: '' }));
      onSaved();
    } catch (error) {
      showToast(apiErrorMessage(error), 'error');
    } finally {
      setSaving(false);
    }
  };

  return <form className={styles.form} onSubmit={submit} noValidate>
    <p className={styles.tip}>Bắt ngẫu nhiên khoảng {DEFAULT_SAMPLE_SIZE} con ở nhiều góc chuồng, cân chung rồi nhập tổng khối lượng — hệ thống tự chia
      ra cân nặng trung bình. Nên cân mỗi tuần một lần, cùng giờ, trước bữa ăn sáng.</p>
    {totalKgInputError && <p className={styles.inlineError}>* Tổng khối lượng phải lớn hơn hoặc bằng 0 kg.</p>}
    <div className={styles.fields}>
      <label className="farmshift-form-group">
        <span className="farmshift-form-label">Ngày cân</span>
        <input className="farmshift-form-control" type="date" max={todayIso()} value={form.date} onChange={event => set('date', event.target.value)} />
        {errors.date && <small className={styles.error}>{errors.date}</small>}
      </label>
      <label className="farmshift-form-group">
        <span className="farmshift-form-label">Số con cân</span>
        <QuantityInput
          inputClassName="farmshift-form-control"
          suffix="con"
          value={form.sampleSize}
          onChange={event => set('sampleSize', event.target.value)}
        />
        {errors.sampleSize && <small className={styles.error}>{errors.sampleSize}</small>}
      </label>
      <label className="farmshift-form-group">
        <span className="farmshift-form-label">Tổng khối lượng (kg)</span>
        <QuantityInput
          allowDecimal
          inputClassName="farmshift-form-control"
          suffix="kg"
          placeholder="VD: 13,5"
          value={form.totalKg}
          onChange={event => set('totalKg', event.target.value)}
          warning={avg != null && avg > 6 && avg <= 500
            ? `Cân bình quân cao bất thường (${formatAmount(avg)} kg/con). Vui lòng kiểm tra lại.`
            : ''}
        />
        {errors.totalKg && <small className={styles.error}>{errors.totalKg}</small>}
      </label>
    </div>
    <div className={styles.result} aria-live="polite">
      <span>Cân nặng trung bình</span>
      <strong>{avg != null ? `${formatAmount(avg)} kg/con` : '—'}</strong>
      {gainKg != null && <small className={gainKg >= 0 ? styles.up : styles.down}>
        {gainKg >= 0 ? <TrendingUp size={15} /> : <TrendingDown size={15} />}
        {' '}{gainKg >= 0 ? '+' : '−'}{grams(Math.abs(gainKg))} so với lần cân {formatDay(previous.date)}
        {gainDays > 0 ? ` (${Math.round((gainKg * 1000) / gainDays).toLocaleString('vi-VN')} g/con/ngày)` : ''}
      </small>}
    </div>
    <label className="farmshift-form-group">
      <span className="farmshift-form-label">Ghi chú</span>
      <input className="farmshift-form-control" maxLength={500} placeholder="Độ đồng đều, con còi..." value={form.note}
        onChange={event => set('note', event.target.value)} />
    </label>
    <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={saving}>{saving ? 'Đang ghi...' : 'Ghi cân mẫu'}</button>
  </form>;
}

function LossHistory({ movements }) {
  const rows = movements.filter(item => item.type === 'DEATH' || item.type === 'CULL')
    .sort((a, b) => b.movementDate.localeCompare(a.movementDate) || b.id - a.id);
  const columns = [
    { key: 'movementDate', label: 'Ngày', render: (_, row) => formatDay(row.movementDate) },
    { key: 'flockCode', label: 'Đàn' },
    { key: 'type', label: 'Loại', isBadge: true, render: (_, row) => <span className={row.type === 'DEATH' ? styles.death : styles.cull}>{row.type === 'DEATH' ? 'Chết' : 'Loại thải'}</span> },
    { key: 'quantity', label: 'Số con', render: (_, row) => <strong>{num(row.quantity)}</strong> },
    { key: 'note', label: 'Ghi chú', hideOnTablet: true, render: (_, row) => row.note || '—' },
    { key: 'photoUrls', label: 'Ảnh', hideOnTablet: true, render: (_, row) => row.photoUrls?.length ? <span className={styles.rowPhotos}>{row.photoUrls.map((url, index) => <a key={url} href={url} target="_blank" rel="noreferrer" title={`Xem ảnh ${index + 1}`}><img src={url} alt={`Ảnh ${index + 1}`} /></a>)}</span> : '—' },
    { key: 'createdBy', label: 'Người ghi', hideOnTablet: true, render: (_, row) => row.createdBy || '—' },
  ];
  return <section className={styles.history}>
    <h3><History size={18} /> Lịch sử chết / loại thải</h3>
    {rows.length === 0 ? <p className={styles.empty}>Chưa ghi nhận con chết hay loại thải nào.</p>
      : <ResponsiveDataTable
          columns={columns}
          data={rows}
          rowKey={row => row.id}
          mode="timeline"
          getTimelineDate={row => formatDay(row.movementDate)}
          tableClassName="farmshift-table"
          renderTimelineItem={row => (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                <strong>Đàn {row.flockCode} · {num(row.quantity)} con</strong>
                <span className={row.type === 'DEATH' ? styles.death : styles.cull}>{row.type === 'DEATH' ? 'Chết' : 'Loại thải'}</span>
              </div>
              {row.note && <div style={{ fontSize: '13.5px', color: '#42545c' }}>{row.note}</div>}
              {row.photoUrls?.length > 0 && <span className={styles.rowPhotos}>{row.photoUrls.map((url, index) => <a key={url} href={url} target="_blank" rel="noreferrer" title={`Xem ảnh ${index + 1}`}><img src={url} alt={`Ảnh ${index + 1}`} /></a>)}</span>}
              {row.createdBy && <small style={{ color: '#64748b' }}>Người ghi: {row.createdBy}</small>}
            </div>
          )}
        />}
  </section>;
}

function WeightHistory({ rows }) {
  const columns = [
    { key: 'date', label: 'Ngày cân', primary: true, render: (_, row) => formatDay(row.date) },
    { key: 'sampleSize', label: 'Số con cân', render: (_, row) => (row.sampleSize ? num(row.sampleSize) : '—') },
    { key: 'quantity', label: 'Cân nặng TB', render: (_, row) => <strong>{formatAmount(row.quantity)} kg</strong> },
    { key: 'gainKg', label: 'Tăng so với lần trước', render: (_, row) => (row.gainKg == null ? '—' : `${row.gainKg >= 0 ? '+' : '−'}${grams(Math.abs(row.gainKg))}`) },
    { key: 'dailyGainG', label: 'Tăng / ngày', render: (_, row) => (row.dailyGainG == null ? '—' : `${Math.round(row.dailyGainG).toLocaleString('vi-VN')} g`) },
    { key: 'note', label: 'Ghi chú', hideOnTablet: true, render: (_, row) => row.note || '—' },
    { key: 'createdBy', label: 'Người ghi', hideOnTablet: true, render: (_, row) => row.createdBy || '—' },
  ];
  return <section className={styles.history}>
    <h3><History size={18} /> Lịch sử cân mẫu</h3>
    {rows.length === 0 ? <p className={styles.empty}>Chưa có lần cân mẫu nào.</p>
      : <ResponsiveDataTable
          columns={columns}
          data={rows}
          rowKey={row => row.id}
          mode="card-on-mobile"
          tableClassName="farmshift-table"
        />}
  </section>;
}

/** Nhật ký một chuồng: số liệu, ghi hao hụt hoặc cân mẫu, lịch sử. */
function BarnPage({ cycleId, barn, initialMode, canRecord, onBack }) {
  const [mode, setMode] = useState(initialMode === 'weight' ? 'weight' : 'loss');
  const [detail, setDetail] = useState({ cycleId: null, data: null, error: '' });
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    let active = true;
    getCycle(cycleId)
      .then(data => { if (active) setDetail({ cycleId, data, error: '' }); })
      .catch(error => { if (active) setDetail({ cycleId, data: null, error: apiErrorMessage(error) }); });
    return () => { active = false; };
  }, [cycleId, revision]);

  useRealtimeRefresh(
    ['/cycles', '/flocks', '/daily-plan', '/daily-plans', '/journal', '/today-tasks', '/barns'],
    () => setRevision(value => value + 1)
  );

  const current = detail.cycleId === cycleId ? detail : { data: null, error: '' };
  const samples = useMemo(() => weighings(current.data?.weightSamples), [current.data]);
  const { data } = current;
  const latest = samples[0];
  const overdue = mode === 'weight' && data && (!latest || daysBetween(latest.date, todayIso()) >= WEIGH_EVERY_DAYS);
  const barnName = data?.barn?.name || barn?.name || 'Chuồng';
  const saved = () => setRevision(value => value + 1);

  return <div className={styles.main}>
    <header className={styles.head}>
      <button type="button" className={styles.back} onClick={onBack}><ArrowLeft size={16} /> Tất cả chuồng</button>
      <div className={styles.title}>
        <h2>{barnName}</h2>
        <small>{data?.barn?.areaName || barn?.areaName}{data ? ` · Lứa ${data.cycle.code}` : ''}
          {data?.metrics?.ageDays != null ? ` · ${data.metrics.ageDays} ngày tuổi` : ''}</small>
      </div>
      {overdue && <span className={styles.alert}>{latest ? `Đã ${daysBetween(latest.date, todayIso())} ngày chưa cân` : 'Chưa cân mẫu lần nào'}</span>}
    </header>
    {current.error ? <p className={styles.state} role="alert">{current.error}</p>
      : !data ? <p className={styles.state} role="status">Đang tải số liệu chuồng...</p>
        : <>
          <BarnKpis metrics={data.metrics} latest={latest} />
          <div className={styles.modes} role="tablist" aria-label="Loại nhật ký">
            {MODES.map(({ value, label, icon: Icon }) => <button key={value} type="button" role="tab" aria-selected={mode === value}
              className={mode === value ? styles.modeActive : ''} onClick={() => setMode(value)}><Icon size={17} /> {label}</button>)}
          </div>
          {mode === 'loss'
            ? <>{canRecord && <LossForm key={cycleId} detail={data} barnName={barnName} onSaved={saved} />}<LossHistory movements={data.movements || []} /></>
            : <>{canRecord && <WeightForm key={cycleId} detail={data} latest={latest} onSaved={saved} />}<WeightHistory rows={samples} /></>}
        </>}
  </div>;
}

/**
 * Ghi nhật ký theo chuồng: mở ra là thẻ các chuồng đang nuôi (công nhân chỉ thấy chuồng được phân công),
 * bấm một chuồng để ghi chết / loại thải (trừ thẳng vào số con) hoặc cân mẫu (cập nhật cân nặng trung bình).
 */
export function BarnJournal({ mode, selectedCycleId, onSelect }) {
  const { user } = useAuth();
  const worker = user?.role === 'ROLE_FARM_WORKER';
  const canRecord = worker || user?.role === 'ROLE_FARM_OWNER';
  const [barns, setBarns] = useState({ loading: true, list: [], error: '' });
  const [barnsRevision, setBarnsRevision] = useState(0);

  // Quay lại danh sách thì tải lại để số con trên thẻ là mới nhất.
  useEffect(() => {
    if (selectedCycleId) return undefined;
    let active = true;
    loadBarns()
      .then(list => { if (active) setBarns({ loading: false, list, error: '' }); })
      .catch(error => { if (active) setBarns({ loading: false, list: [], error: apiErrorMessage(error) }); });
    return () => { active = false; };
  }, [selectedCycleId, barnsRevision]);

  useRealtimeRefresh(
    ['/cycles', '/flocks', '/daily-plan', '/daily-plans', '/journal', '/today-tasks', '/barns'],
    () => setBarnsRevision(value => value + 1),
    { enabled: !selectedCycleId }
  );

  if (selectedCycleId) {
    return <BarnPage key={selectedCycleId} cycleId={selectedCycleId} barn={barns.list.find(barn => barn.cycleId === selectedCycleId)}
      initialMode={mode} canRecord={canRecord} onBack={() => onSelect(null)} />;
  }
  if (barns.loading) return <p className={styles.state} role="status">Đang tải danh sách chuồng...</p>;
  if (barns.error) return <p className={styles.state} role="alert">{barns.error}</p>;
  if (!barns.list.length) {
    return <p className={styles.state}>{worker ? 'Bạn chưa được phân công chuồng nào đang nuôi. Liên hệ chủ trại để được phân công.'
      : 'Chưa có chuồng nào đang nuôi.'}</p>;
  }
  return <>
    <p className={styles.intro}>Chọn chuồng để ghi chết, loại thải hoặc cân mẫu.</p>
    <BarnCards barns={barns.list} onOpen={onSelect} />
  </>;
}
