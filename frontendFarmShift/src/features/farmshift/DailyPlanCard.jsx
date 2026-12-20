import { usePermissions } from '../../hooks/usePermissions';
import { useEffect, useState } from 'react';
import { AlertTriangle, Check, CheckCircle2, ClipboardCheck, Clock, Droplets, Scissors, Settings, SlidersHorizontal, Syringe, Thermometer, Utensils, Pill } from 'lucide-react';
import { METHODS, formatAmount, isTaskOverdue, labelOf, todayIso } from './farmAreaOptions';
import { QuantityInput } from '../../components/QuantityInput/QuantityInput';
import { formatInventoryOption } from '../../utils/selectFormatters';
import styles from './DailyPlanCard.module.css';

const SECTIONS = [
  { category: 'FEED', label: 'Cho ăn', icon: Utensils },
  { category: 'VACCINE', label: 'Vắc-xin', icon: Syringe },
  { category: 'DRINKING_MEDICINE', label: 'Lịch uống thuốc', icon: Droplets },
  { category: 'MEDICINE', label: 'Thuốc trộn', icon: Pill },
  { category: 'CARE_PROCEDURE', label: 'Thủ thuật chăm sóc', icon: Scissors },
  { category: 'TEMPERATURE', label: 'Nhiệt độ', icon: Thermometer },
];
const MEASURED = ['FEED', 'VACCINE', 'MEDICINE', 'DRINKING_MEDICINE'];
const money = value => `${Number(value || 0).toLocaleString('vi-VN')}đ`;
const estimatedMoney = value => `${Number(value || 0).toLocaleString('vi-VN', { maximumFractionDigits: 2 })}đ`;
const formatFeedAmount = value => value == null || value === '' ? '—' : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 2 });
const time = value => (value ? new Date(value).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }) : '');
const mealDoneAt = value => {
  if (!value) return '';
  const date = new Date(/(?:Z|[+-]\d{2}:\d{2})$/i.test(value) ? value : `${value}+07:00`);
  if (Number.isNaN(date.getTime())) return '';
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Bangkok', day: '2-digit', month: '2-digit', year: 'numeric',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(date).map(part => [part.type, part.value]));
  return `${parts.hour} : ${parts.minute} ( ${parts.day}-${parts.month}-${parts.year} )`;
};
const sameEmail = (a, b) => Boolean(a && b && String(a).trim().toLowerCase() === String(b).trim().toLowerCase());

const title = task => (task.category === 'FEED' && task.meal ? `Cữ ${task.meal}${task.mealsPerDay ? `/${task.mealsPerDay}` : ''} · ${task.name}` : task.name);

/** Hiển thị lượng dùng của việc kèm hướng dẫn nguyên bao / cám mở bao. */
const amountText = (task, roundFeed = false) => {
  const quantity = task.plannedQuantity;
  if (task.done?.actualQuantity != null) return doneActualText(task.done, task);
  if (quantity == null) return null;
  const mainQuantity = task.category === 'FEED' ? formatFeedAmount(quantity) : formatAmount(quantity);
  const main = `${mainQuantity} ${task.unit || ''}`.trim();
  if (task.category === 'FEED' && task.stockUnit && task.bagsToOpen != null) {
    const opened = Number(task.openedFeedKg || 0);
    if (task.bagsToOpen === 0) {
      return `${main} · dùng cám đã mở tại chuồng`;
    }
    return `${main} · xuất ${formatAmount(task.bagsToOpen)} bao mới · hiện còn dư ${formatFeedAmount(opened)} kg cám đã mở`;
  }
  const stockQuantity = roundFeed && /^bao\b/i.test(task.stockUnit || '')
    ? formatFeedAmount(task.plannedStock) : formatAmount(task.plannedStock);
  return task.plannedStock != null && task.stockUnit ? `${main} = ${stockQuantity} ${task.stockUnit}` : main;
};

const doneActualText = (done, task) => {
  const quantity = done.actualQuantity;
  const mainQuantity = task.category === 'FEED' ? formatFeedAmount(quantity) : formatAmount(quantity);
  const main = `${mainQuantity} ${task.unit || ''}`.trim();
  if (task.category === 'FEED' && done.stockQuantity != null) {
    if (Number(done.stockQuantity) === 0) return `${main} (dùng cám đã mở tại chuồng)`;
    return `${main} · xuất kho ${formatAmount(done.stockQuantity)} ${task.stockUnit || 'bao'}`;
  }
  return done.stockQuantity != null && task.stockUnit
    ? `${main} = ${formatAmount(done.stockQuantity)} ${task.stockUnit}`
    : main;
};

/**
 * Phiếu việc một ngày của một chuồng. Công nhân bấm "Xong" khi làm đúng kế hoạch, "Khác kế hoạch" khi lượng thực tế khác
 * (bắt buộc ghi lý do nếu lệch nhiều). onConfirm trả về thông báo lỗi (chuỗi) hoặc null khi thành công.
 */
export function DailyPlanCard({ plan, userEmail, role, busyKey, onConfirm, onConfirmAssigned, onToggleRoutine, onConfigureRoutine, showHeader = true, hideDone = false, compact = false }) {
  const { can } = usePermissions();
  const [editing, setEditing] = useState(null);
  const [errors, setErrors] = useState({});
  const [sourceSelections, setSourceSelections] = useState({});
  const isOwner = role === 'ROLE_FARM_OWNER';
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), 30000);
    return () => clearInterval(timer);
  }, []);
  const future = plan.date > todayIso(now);
  const canAct = !future && can('journal.check', isOwner || role === 'ROLE_FARM_WORKER');
  const overdue = task => isTaskOverdue(plan.date, task, now);
  const overdueLabel = task => overdue(task) && <small className={styles.overdueText}><AlertTriangle size={14} />{plan.date < todayIso(now) ? 'Quá hạn · chưa hoàn thành' : 'Quá giờ · chưa hoàn thành'}</small>;
  const assigned = plan.assignedTasks || [];
  const routine = plan.routineTasks || [];
  const total = plan.tasks.length + assigned.length + routine.length;
  const doneTotal = plan.doneCount + assigned.filter(task => task.done).length + routine.filter(task => task.done).length;
  const progress = total ? Math.round((doneTotal / total) * 100) : 0;
  const ages = [...new Set(plan.flocks.map(flock => flock.ageDays))].sort((a, b) => a - b);

  const run = async (task, action) => {
    setErrors(current => ({ ...current, [task.key]: undefined }));
    const message = await action();
    if (message) setErrors(current => ({ ...current, [task.key]: message }));
    else if (editing?.key === task.key) setEditing(null);
  };
  const sourceExtra = task => sourceSelections[task.key] ? { sourceItemId: Number(sourceSelections[task.key]) } : {};
  const quickDone = task => run(task, () => onConfirm(plan, task, sourceExtra(task)));
  const saveDifferent = task => run(task, () => onConfirm(plan, task, {
    actualQuantity: MEASURED.includes(task.category) && editing.quantity !== '' ? Number(editing.quantity) : undefined,
    note: editing.note.trim() || undefined,
    ...sourceExtra(task),
  }));
  // Việc được giao dùng khóa riêng ("A<id>") để báo lỗi / trạng thái đang lưu không lẫn với việc theo chương trình.
  const assignedKey = task => `A${task.id}`;
  const runAssigned = async (task, action) => {
    setErrors(current => ({ ...current, [assignedKey(task)]: undefined }));
    const message = await action();
    if (message) setErrors(current => ({ ...current, [assignedKey(task)]: message }));
  };

  // Lịch trong ngày: cữ ăn và việc giao có giờ xếp theo giờ; vắc-xin, thuốc, nhiệt độ và việc không hẹn giờ để ở "Trong ngày".
  const visible = task => !(hideDone && task.done);
  const slots = new Map();
  const slotAt = at => {
    if (!slots.has(at)) slots.set(at, { feed: [], assigned: [], meals: [] });
    return slots.get(at);
  };
  plan.tasks.filter(task => task.category === 'FEED' && task.time && visible(task)).forEach(task => {
    const slot = slotAt(task.time);
    slot.feed.push(task);
    if (task.meal && !slot.meals.includes(task.meal)) slot.meals.push(task.meal);
  });
  assigned.filter(task => task.dueTime && visible(task)).forEach(task => slotAt(String(task.dueTime).slice(0, 5)).assigned.push(task));
  const timeline = [...slots.entries()].sort(([a], [b]) => a.localeCompare(b));
  const allDay = SECTIONS.map(section => ({ ...section,
    tasks: plan.tasks.filter(task => task.category === section.category && !(task.category === 'FEED' && task.time) && visible(task)) }))
    .filter(section => section.tasks.length);
  const allDayAssigned = assigned.filter(task => !task.dueTime && visible(task));
  const visibleRoutine = routine.filter(item => !(hideDone && item.done));
  const showRoutineSection = visibleRoutine.length > 0 || (isOwner && Boolean(onConfigureRoutine));

  const renderTask = task => {
    const done = task.done;
    const busy = busyKey === `${plan.cycleId}:${task.key}`;
    const isEditing = canAct && !done && editing?.key === task.key;
    const roundFeed = compact && task.category === 'FEED';
    const quantity = done?.actualQuantity ?? task.plannedQuantity;
    const stockQuantity = done ? done.stockQuantity : task.plannedStock;
    const repeatedDrinkingAmount = compact && task.category === 'DRINKING_MEDICINE'
      && quantity != null && stockQuantity != null && Number(quantity) === Number(stockQuantity)
      && task.unit?.trim().toLocaleLowerCase('vi-VN') === task.stockUnit?.trim().toLocaleLowerCase('vi-VN');
    const planned = repeatedDrinkingAmount ? `${formatAmount(quantity)} ${task.unit}` : amountText(task, roundFeed);
    return <li key={task.key} className={`${styles.task} ${done ? styles.done : ''} ${done?.deviated ? styles.deviated : ''} ${overdue(task) ? styles.overdue : ''}`}>
      <div className={styles.info}>
        <strong>{title(task)}</strong>
        {overdueLabel(task)}
        <span className={styles.amount}>
          {task.category === 'TEMPERATURE' ? `Giữ ${formatAmount(task.tempMin)} – ${formatAmount(task.tempMax)} °C` : planned || (MEASURED.includes(task.category) ? 'Chưa tính được lượng' : '')}
        </span>
        {/* Bản gọn (trang chuồng) ẩn liều lượng và phần chia theo đàn; xem đủ ở trang Việc hôm nay. */}
        {!compact && <small>
          {[task.method && labelOf(METHODS, task.method), task.doseText, task.note].filter(Boolean).join(' · ')}
        </small>}
        {!(compact && ['FEED', 'DRINKING_MEDICINE'].includes(task.category)) && (done ? done.cost : task.plannedCost) != null && <small className={styles.planned}>{done ? 'Đã ghi' : 'Dự kiến'} {estimatedMoney(done ? done.cost : task.plannedCost)}</small>}
        {task.stockEnough === false && !done && <small className={styles.short}>Kho không đủ: còn {formatAmount(task.stockOnHand)} {task.stockUnit}</small>}
        {!done && task.stockSources?.length === 1 && <small>Xuất từ: {task.stockSources[0].warehouseName}</small>}
        {!done && task.stockSources?.length > 1 && <label>Xuất từ
          <select className="farmshift-form-control" value={sourceSelections[task.key] || ''} disabled={busy || !canAct}
            aria-label={`Kho nguồn ${title(task)}`} onChange={event => {
              const val = event.target.value;
              setSourceSelections(current => ({ ...current, [task.key]: val }));
              if (errors[task.key]) setErrors(current => ({ ...current, [task.key]: undefined }));
            }}>
            <option value="">Chọn kho xuất...</option>
            {task.stockSources.map(source => (
              <option key={source.itemId} value={source.itemId} disabled={Number(source.stock || 0) <= 0}>
                {formatInventoryOption({ name: source.warehouseName, stock: source.stock, unitName: source.unitName })}
              </option>
            ))}
          </select>
        </label>}
        {done && <small className={styles.doneLine}>
          <Check size={13} />Xong lúc {compact && task.category === 'FEED' ? mealDoneAt(done.doneAt) : time(done.doneAt)}{!compact && <>
          {` · ${done.doneByName || done.doneBy}`}
          {done.actualQuantity != null && (done.deviated || task.plannedQuantity == null || Number(done.actualQuantity) !== Number(task.plannedQuantity) || task.category === 'FEED')
            && ` · thực tế ${doneActualText(done, task)}`}
          {done.cost != null && Number(done.cost) > 0 && ` · ${money(done.cost)}`}
          {done.note && ` · ${done.note}`}</>}
        </small>}
        {errors[task.key] && <small role="alert" className={styles.error}>{errors[task.key]}</small>}
        {isEditing && <div className={styles.editor}>
          {MEASURED.includes(task.category) && <label>Lượng thực tế ({task.unit || 'đơn vị'})
            <QuantityInput allowDecimal suffix={task.unit || ''} inputClassName="farmshift-form-control" value={editing.quantity}
              onChange={event => setEditing({ ...editing, quantity: event.target.value })} autoFocus />
            {task.category === 'FEED' && (() => {
              const bagUnitKg = (task.plannedQuantity > 0 && task.plannedStock > 0)
                ? Number(task.plannedQuantity) / Number(task.plannedStock)
                : 25;
              const currentQty = Number(editing.quantity || 0);
              const bumpBy = (bags) => {
                const nextVal = Math.round((Math.max(0, currentQty) + bags * bagUnitKg) * 1000) / 1000;
                setEditing({ ...editing, quantity: String(nextVal) });
              };
              return <div className={styles.quickChips} data-testid="feed-quick-chips">
                {task.plannedQuantity != null && (
                  <button type="button" className={styles.quickChip}
                    onClick={() => setEditing({ ...editing, quantity: String(task.plannedQuantity) })}>
                    Đúng kế hoạch
                  </button>
                )}
                <button type="button" className={styles.quickChip} onClick={() => bumpBy(0.5)}>+0.5 bao</button>
                <button type="button" className={styles.quickChip} onClick={() => bumpBy(1)}>+1 bao</button>
              </div>;
            })()}
          </label>}
          <label>Lý do / ghi chú
            <input className="farmshift-form-control" value={editing.note} maxLength={1000} placeholder="Ví dụ: gà bỏ ăn do nóng"
              onChange={event => setEditing({ ...editing, note: event.target.value })} /></label>
          <div className={styles.editorActions}>
            <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setEditing(null)} disabled={busy}>Hủy</button>
            <button type="button" className={`farmshift-btn ${styles.doneButton}`} onClick={() => saveDifferent(task)} disabled={busy}>Lưu</button>
          </div>
        </div>}
      </div>
      {canAct && !done && <div className={styles.actions}>
        {!isEditing && <>
            <button type="button" className={`farmshift-btn ${styles.doneButton}`} onClick={() => quickDone(task)} disabled={busy}
              aria-label={`Xong ${title(task)}`}><Check size={15} />{busy ? 'Đang lưu...' : 'Xong'}</button>
            <button type="button" className={styles.otherButton} disabled={busy} aria-label={`Khác kế hoạch ${title(task)}`}
              onClick={() => setEditing({ key: task.key, quantity: task.plannedQuantity == null ? '' : String(task.plannedQuantity), note: '' })}>
              <SlidersHorizontal size={13} />Khác kế hoạch</button>
          </>}
      </div>}
    </li>;
  };

  const renderAssigned = (task, tagged = false) => {
    const busy = busyKey === `${plan.cycleId}:${assignedKey(task)}`;
    const mine = isOwner || sameEmail(task.assignee?.email, userEmail);
    // Chuồng chỉ có một người phụ trách và việc giao đúng người đó thì "Giao cho …" lặp lại phần Phụ trách ở đầu thẻ.
    const soleWorker = plan.workers?.length === 1 && plan.workers[0].id === task.assignee.id;
    const showTime = task.dueTime && !compact;
    return <li key={task.id} className={`${styles.task} ${task.done ? styles.done : ''} ${overdue(task) ? styles.overdue : ''}`}>
      <div className={styles.info}>
        <strong>{task.title}{tagged && <span className={styles.tag}>Việc được giao</span>}</strong>
        {overdueLabel(task)}
        {(showTime || !soleWorker) && <small className={styles.assignedMeta}>
          {showTime && <><Clock size={13} />{String(task.dueTime).slice(0, 5)}{!soleWorker && ' · '}</>}{!soleWorker && `Giao cho ${task.assignee.fullName}`}
        </small>}
        {task.note && !compact && <small>{task.note}</small>}
        {task.done && <small className={styles.doneLine}><Check size={13} />Xong lúc {time(task.done.doneAt)}
          {!compact && ` · ${task.done.doneByName || task.done.doneBy}`}{!compact && task.done.note && ` · ${task.done.note}`}</small>}
        {errors[assignedKey(task)] && <small role="alert" className={styles.error}>{errors[assignedKey(task)]}</small>}
      </div>
      {canAct && mine && onConfirmAssigned && !task.done && <div className={styles.actions}>
        {<button type="button" className={`farmshift-btn ${styles.doneButton}`} disabled={busy} aria-label={`Xong ${task.title}`}
            onClick={() => runAssigned(task, () => onConfirmAssigned(plan, task))}><Check size={15} />{busy ? 'Đang lưu...' : 'Xong'}</button>}
      </div>}
    </li>;
  };

  const renderRoutine = item => {
    const busy = busyKey === `${plan.cycleId}:R:${item.code}`;
    return <li key={item.code} className={`${styles.task} ${item.done ? styles.done : ''} ${overdue(item) ? styles.overdue : ''}`}>
      <div className={styles.info}>
        <strong>{item.title}</strong>
        {overdueLabel(item)}
        {item.done && <small className={styles.doneLine}><Check size={13} />Xong lúc {time(item.done.doneAt)}
          {!compact && ` · ${item.done.doneByName || item.done.doneBy}`}{!compact && item.done.note && ` · ${item.done.note}`}</small>}
        {errors[`R:${item.code}`] && <small role="alert" className={styles.error}>{errors[`R:${item.code}`]}</small>}
      </div>
      {canAct && onToggleRoutine && !item.done && <div className={styles.actions}>
        {<button type="button" className={`farmshift-btn ${styles.doneButton}`} disabled={busy} aria-label={`Xong ${item.title}`}
            onClick={() => run({ key: `R:${item.code}` }, () => onToggleRoutine(plan, item))}><Check size={15} />{busy ? 'Đang lưu...' : 'Xong'}</button>}
      </div>}
    </li>;
  };

  return <section className={`${styles.card} ${compact ? styles.compact : ''}`} aria-label={`Phiếu việc ${plan.barnName}`}>
    {showHeader && <header className={styles.header}>
      <div>
        <h3>{plan.barnName} <span>· {plan.areaName}</span></h3>
        <p>{Number(plan.headcount) > 0
          ? <>{formatAmount(plan.headcount)} con · ngày tuổi {ages.length > 1 ? `${ages[0]}–${ages[ages.length - 1]}` : ages[0] ?? '—'}{plan.flocks.length > 1 && ` · ${plan.flocks.length} đàn`}</>
          : 'Chưa nhập đàn'}</p>
        {plan.workers && <p className={styles.workers}>Phụ trách: {plan.workers.length ? plan.workers.map(worker => worker.fullName).join(', ') : 'chưa phân công'}</p>}
      </div>
      <div className={styles.progress} aria-label={`Đã xong ${doneTotal}/${total} việc`}>
        <strong>{doneTotal}/{total}</strong><span>việc</span>
        <div className={styles.bar}><i style={{ width: `${progress}%` }} /></div>
        {plan.plannedCost != null && <small>Dự kiến cả ngày: {money(plan.plannedCost)}</small>}
        {plan.doneCost != null && <small>Chi phí đã ghi: {money(plan.doneCost)}</small>}
      </div>
    </header>}

    {compact && !showHeader && plan.workers?.length > 0 && <p className={styles.workers} style={{ margin: '0 0 10px 0' }}>Phụ trách: <strong>{plan.workers.map(w => w.fullName).join(', ')}</strong></p>}

    {future && <p className={styles.empty}>Lịch dự kiến · Chỉ được xác nhận hoàn thành từ ngày làm việc.</p>}
    {plan.warnings.length > 0 && <ul className={styles.warnings}>
      {plan.warnings.map(warning => <li key={warning}><AlertTriangle size={14} />{warning}</li>)}
    </ul>}

    {plan.openedFeeds?.length > 0 && <div className={styles.openedFeedStrip} data-testid="opened-feed-strip">
      <strong>Cám đang mở bao tại chuồng:</strong>
      {plan.openedFeeds.map(feed => (
        <span key={feed.productId || feed.id} className={styles.openedFeedChip}>
          {feed.feedName}: <strong>{formatFeedAmount(feed.remainingKg)} kg</strong>
        </span>
      ))}
    </div>}

    {plan.tasks.length === 0 && assigned.length === 0 && routine.length === 0 && !(isOwner && onConfigureRoutine) ? <p className={styles.empty}>Không có việc cho ngày này.</p>
      : <div className={styles.schedule} aria-label="Lịch việc trong ngày">
        {(allDay.length > 0 || allDayAssigned.length > 0 || showRoutineSection) && <div className={styles.slot}>
          <div className={`${styles.slotTime} ${styles.slotAllDay}`}><strong>Trong ngày</strong><small>không hẹn giờ</small></div>
          <div className={`${styles.slotTasks} ${styles.allDayTasks}`}>
            {showRoutineSection && <div className={styles.section} data-testid="routine-tasks-bar">
              <div className={styles.sectionHead}>
                <h4><CheckCircle2 size={15} />Việc hằng ngày của chuồng</h4>
                {isOwner && onConfigureRoutine && (
                  <button
                    type="button"
                    className={styles.routineConfigBtn}
                    aria-label="Cài đặt việc hằng ngày của chuồng"
                    onClick={() => onConfigureRoutine(plan)}
                  >
                    <Settings size={14} aria-hidden="true" />
                    <span>Cài đặt</span>
                  </button>
                )}
              </div>
              {visibleRoutine.length > 0 ? <ul>{visibleRoutine.map(renderRoutine)}</ul>
                : <p className={styles.routineEmpty}>
                  {routine.length === 0
                    ? 'Chưa bật việc hằng ngày nào cho chuồng này. Bấm Cài đặt để chọn nhanh.'
                    : 'Đã hoàn thành tất cả việc hằng ngày.'}
                </p>}
            </div>}
            {allDay.map(section => {
              const Icon = section.icon;
              return <div key={section.category} className={styles.section}>
                <h4><Icon size={15} />{section.label}</h4>
                <ul>{section.tasks.map(renderTask)}</ul>
              </div>;
            })}
            {allDayAssigned.length > 0 && <div className={styles.section}>
              <h4><ClipboardCheck size={15} />Việc được giao</h4>
              <ul>{allDayAssigned.map(task => renderAssigned(task))}</ul>
            </div>}
          </div>
        </div>}
        {timeline.map(([at, slot]) => <div key={at} className={styles.slot}>
          <div className={styles.slotTime}><strong>{at}</strong>{slot.meals.length > 0 && <small><Utensils size={13} />Cữ {slot.meals.join(', ')}</small>}</div>
          <ul className={styles.slotTasks}>
            {slot.feed.map(renderTask)}
            {slot.assigned.map(task => renderAssigned(task, true))}
          </ul>
        </div>)}
      </div>}
  </section>;
}
