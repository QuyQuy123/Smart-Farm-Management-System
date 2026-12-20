import { dataCache, buildCacheKey } from '../../services/dataCache';
import { useEffect, useState } from 'react';
import { ArrowLeft, CheckCircle2, ChevronLeft, ChevronRight, Circle, Clock, MapPinned, Pencil, Plus, Settings, Trash2, UserCog, Users, Warehouse } from 'lucide-react';
import { useNotification } from '../../context/NotificationContext';
import { deleteWorkTask, getWorkBoard, setBarnRoutineTasks, setBarnWorkers, createWorkTask, updateWorkTask } from '../../services/workAssignmentService';
import { FormDialog } from './CycleDialogs';
import { Dialog } from './FarmAreaDialogs';
import { RoutineTasksSettingsDialog } from './RoutineTasksSettingsDialog';
import { DEFAULT_ROUTINE_CODES, ROUTINE_TASK_PRESETS, addDaysIso, apiErrorMessage, formatAmount, formatDay, isCustomRoutineCode, routineTaskTitle, todayIso } from './farmAreaOptions';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';
import styles from './WorkAssignmentView.module.css';

/** 3 việc hằng ngày cơ bản hiển thị trực tiếp để bật/tắt 1 chạm; các việc khác & việc tự định nghĩa mở trong Cài đặt. */
const ROUTINE_PRESETS = ROUTINE_TASK_PRESETS.slice(0, 3);

/** Việc chăm sóc hay giao, để chủ trại bấm chọn nhanh khi giao việc. */
const COMMON_TASKS = ['Thay trấu', 'Vệ sinh máng', 'Xịt rửa chuồng', 'Kiểm tra quạt, đèn sưởi', 'Sát trùng lối đi, hố sát trùng'];
const REPEAT_OPTIONS = [
  { value: 'ONCE', label: 'Không lặp (làm một ngày)' },
  { value: 'UNTIL', label: 'Lặp mỗi ngày đến ngày…' },
  { value: 'RANGE', label: 'Lặp mỗi ngày từ ngày … đến ngày …' },
];
const time = value => (value ? String(value).slice(0, 5) : '');
/** Tên gọi (chữ cuối của họ tên) cho gọn trên ô chuồng: "Nông Thị Hằng" → "Hằng". */
const givenName = name => String(name || '').trim().split(/\s+/).pop();

/** Tình trạng một chuồng trên sơ đồ: chưa có người phụ trách / còn việc giao / đã xong việc giao / chưa giao việc. */
const barnState = barn => {
  if (barn.activeCycleId && barn.workers.length === 0) return 'unassigned';
  if (barn.tasks.length === 0) return 'idle';
  return barn.tasks.every(task => task.done) ? 'done' : 'pending';
};
const STATE_LABELS = { unassigned: 'Chưa có người phụ trách', pending: 'Còn việc giao', done: 'Đã xong việc giao', idle: 'Chưa giao việc' };

/** Gom chuồng theo khu, giữ thứ tự khu như danh sách chuồng. */
const groupAreas = barns => {
  const areas = new Map();
  barns.forEach(barn => {
    if (!areas.has(barn.areaId)) areas.set(barn.areaId, { areaId: barn.areaId, areaName: barn.areaName, barns: [] });
    areas.get(barn.areaId).barns.push(barn);
  });
  return [...areas.values()].map(area => {
    const tasks = area.barns.flatMap(barn => barn.tasks);
    return { ...area, taskCount: tasks.length, doneCount: tasks.filter(task => task.done).length,
      headcount: area.barns.reduce((sum, barn) => sum + barn.headcount, 0),
      unassigned: area.barns.filter(barn => barnState(barn) === 'unassigned').length };
  });
};

/** Chọn nhiều công nhân phụ trách một chuồng. */
function BarnWorkersDialog({ barn, workers, onClose, onSaved }) {
  const [chosen, setChosen] = useState(() => new Set(barn.workers.map(worker => worker.id)));
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const toggle = id => setChosen(current => {
    const next = new Set(current);
    if (next.has(id)) next.delete(id); else next.add(id);
    return next;
  });
  const save = async () => {
    setSaving(true);
    setError('');
    try {
      await setBarnWorkers(barn.barnId, [...chosen]);
      onSaved(`Đã cập nhật công nhân phụ trách ${barn.barnName}.`);
    } catch (requestError) {
      setError(apiErrorMessage(requestError));
      setSaving(false);
    }
  };
  const [initialIds] = useState(() => barn.workers.map(worker => worker.id).sort().join(','));
  const isDirty = [...chosen].sort().join(',') !== initialIds;
  return <Dialog title={`Phân công chuồng ${barn.barnName}`} labelId="barn-workers-title" busy={saving} isDirty={isDirty} onClose={onClose}>
    <div className={styles.dialogBody}>
      <p className={styles.dialogIntro}>Chọn công nhân phụ trách chuồng. Họ sẽ thấy phiếu việc của chuồng này ở mục Việc hôm nay.</p>
      {error && <p role="alert" className={styles.dialogError}>{error}</p>}
      {workers.length === 0 ? <p className={styles.empty}>Chưa có tài khoản công nhân. Thêm ở Tài khoản &amp; Nhân sự.</p>
        : <ul className={styles.pickList}>{workers.map(worker => <li key={worker.id}>
          <label className={chosen.has(worker.id) ? styles.picked : ''}>
            <input type="checkbox" checked={chosen.has(worker.id)} onChange={() => toggle(worker.id)} disabled={saving} />
            <span><strong>{worker.fullName}</strong><small>{worker.email} · đang phụ trách {worker.barnCount} chuồng</small></span>
          </label>
        </li>)}</ul>}
    </div>
    <footer className={styles.dialogFooter}>
      <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={onClose} disabled={saving}>Bỏ qua</button>
      <button type="button" className={`farmshift-btn ${styles.primary}`} onClick={save} disabled={saving} aria-busy={saving}>
        {saving ? 'Đang lưu...' : `Lưu (${chosen.size} người)`}</button>
    </footer>
  </Dialog>;
}

/**
 * Tab "Phân công" trong màn Việc hôm nay (chủ trại): công nhân phụ trách từng chuồng và việc giao thêm hằng ngày.
 * Ngày do màn Việc hôm nay chọn. Công nhân chỉ thấy phiếu việc và việc được giao của chuồng mình phụ trách.
 */
/** onSummary({ done, total }): trang Việc hôm nay hiện số việc giao đã xong trên thanh công cụ thay cho dòng tổng kết ở đây. */
export function WorkAssignmentPanel({ date, onSummary, onDateChange }) {
  const { showToast } = useNotification();
  const today = todayIso();
  const [revision, setRevision] = useState(0);
  const [workerFilter, setWorkerFilter] = useState(null);
  // Sơ đồ khu → bấm khu mở cả khu, bấm ô chuồng mở riêng chuồng đó.
  const [focus, setFocus] = useState({ areaId: null, barnId: null });
  const [state, setState] = useState(() => { const board = dataCache.peekStale(buildCacheKey('/work-assignments', { date: date || undefined })); return { key: board ? `${date}:0` : null, board, error: '' }; });
  const [modal, setModal] = useState(null);
  const requestKey = `${date}:${revision}`;

  useEffect(() => {
    let cancelled = false;
    getWorkBoard(date)
      .then(board => { if (!cancelled) setState({ key: requestKey, board, error: '' }); })
      .catch(error => { if (!cancelled) setState(current => ({ ...current, key: requestKey, error: apiErrorMessage(error) })); });
    return () => { cancelled = true; };
  }, [date, requestKey]);

  useRealtimeRefresh(
    ['/work-assignments', '/work-tasks', '/barn-responsibilities', '/barns', '/farm-areas', '/areas', '/cycles'],
    () => setRevision(value => value + 1)
  );

  const loading = state.key === null || !state.key.startsWith(`${date}:`);
  const board = state.board;
  const displayedDate = board?.date || date;
  const done = message => { setModal(null); showToast(message, 'success'); setRevision(value => value + 1); };
  const [routineBusyBarnId, setRoutineBusyBarnId] = useState(null);
  const toggleRoutinePreset = async (barn, code) => {
    if (routineBusyBarnId === barn.barnId) return;
    const current = Array.isArray(barn.routineTaskCodes) ? barn.routineTaskCodes : DEFAULT_ROUTINE_CODES;
    let next;
    if (current.includes(code)) {
      next = current.filter(item => item !== code);
    } else {
      const presetOrder = ROUTINE_TASK_PRESETS.map(p => p.code).filter(c => c === code || current.includes(c));
      const extras = current.filter(item => isCustomRoutineCode(item));
      next = [...presetOrder, ...extras];
    }
    setRoutineBusyBarnId(barn.barnId);
    try {
      await setBarnRoutineTasks(barn.barnId, next);
      showToast(`Đã cập nhật việc hằng ngày mặc định cho ${barn.barnName}.`, 'success');
      setRevision(value => value + 1);
    } catch (requestError) {
      showToast(apiErrorMessage(requestError), 'error');
    } finally {
      setRoutineBusyBarnId(null);
    }
  };
  const ofWorker = barn => !workerFilter || barn.workers.some(worker => worker.id === workerFilter)
    || barn.tasks.some(task => task.assignee.id === workerFilter);
  const areas = board ? groupAreas(board.barns) : [];
  const area = areas.find(item => item.areaId === focus.areaId);
  const focusBarn = area?.barns.find(barn => barn.barnId === focus.barnId);
  // Đã mở một khu / chuồng thì thanh lọc công nhân ẩn đi, nên ở đây hiện đủ chuồng của khu, không lọc ngầm.
  const barns = !area ? [] : focusBarn ? [focusBarn] : area.barns;
  const shownAreas = areas.filter(item => item.barns.some(ofWorker));
  const allTasks = board ? board.barns.flatMap(barn => barn.tasks) : [];
  const doneTasks = allTasks.filter(task => task.done).length;
  useEffect(() => { if (onSummary) onSummary(board ? { done: doneTasks, total: allTasks.length } : null); }, [onSummary, board, doneTasks, allTasks.length]);
  const unassigned = board ? board.barns.filter(barn => barn.activeCycleId && barn.workers.length === 0).length : 0;

  const openTask = (barn, task) => {
    if (barn.workers.length === 0) {
      showToast(`Chuồng ${barn.barnName} chưa có công nhân phụ trách. Hãy phân công trước khi giao việc.`, 'error');
      return;
    }
    const editing = Boolean(task);
    const staleAssignee = editing && !barn.workers.some(worker => String(worker.id) === String(task.assignee?.id));
    const initialAssigneeId = !editing
      ? String(barn.workers[0].id)
      : !staleAssignee
        ? String(task.assignee.id)
        : barn.workers.length === 1
          ? String(barn.workers[0].id)
          : '';
    const assigneeOptions = staleAssignee && barn.workers.length > 1
      ? [{ value: '', label: '-- Chọn công nhân mới --' }, ...barn.workers.map(worker => ({ value: String(worker.id), label: worker.fullName }))]
      : barn.workers.map(worker => ({ value: String(worker.id), label: worker.fullName }));
    // Việc giao lưu startDate–endDate; form cho chọn: một ngày, lặp mỗi ngày từ ngày đang xem đến ngày X, hoặc lặp trong khung từ ngày … đến ngày ….
    const start = date < today ? today : date;
    const repeat = !editing || task.endDate === task.startDate ? 'ONCE' : task.startDate === start ? 'UNTIL' : 'RANGE';
    const span = editing && repeat !== 'ONCE' ? { fromDate: task.startDate, toDate: task.endDate } : { fromDate: start, toDate: '' };
    setModal({
      kind: 'form',
      title: editing ? `Sửa việc · ${barn.barnName}` : `Giao việc · ${barn.barnName}`,
      warning: staleAssignee
        ? `Công nhân cũ (${task.assignee?.fullName || 'không xác định'}) không còn phụ trách chuồng này — vui lòng xác nhận chuyển sang công nhân mới.`
        : undefined,
      intro: 'Việc hiện trong phiếu việc của chuồng ở mục Việc hôm nay; công nhân bấm Xong khi làm xong. Chọn "Lặp lại" để giao việc mỗi ngày, hoặc chỉ trong một khung ngày.',
      initial: editing
        ? { assigneeId: initialAssigneeId, taskTitle: task.title, dueTime: time(task.dueTime), repeat, onceDate: task.startDate, ...span, note: task.note || '' }
        : { assigneeId: initialAssigneeId, taskTitle: '', dueTime: '', repeat, onceDate: start, ...span, note: '' },
      fields: [
        { key: 'assigneeId', label: 'Công nhân', type: 'select', required: true, options: assigneeOptions },
        { key: 'dueTime', label: 'Giờ làm', type: 'time', hint: 'Không bắt buộc.' },
        // Khóa không đặt là 'title' vì FormDialog dùng id cycle-form-title cho tiêu đề hộp thoại.
        {
          key: 'taskTitle',
          label: 'Tên công việc',
          required: true,
          full: true,
          placeholder: `Ví dụ: ${COMMON_TASKS.slice(0, 3).join(', ')}`,
          render: (props, setValue) => (
            <>
              <input {...props} maxLength={200} placeholder={`Ví dụ: ${COMMON_TASKS.slice(0, 3).join(', ')}`} />
              <div className={styles.quickTaskBar} aria-label="Chọn nhanh công việc">
                <span className={styles.quickTaskLabel}>Chọn nhanh:</span>
                {COMMON_TASKS.map(item => (
                  <button
                    key={item}
                    type="button"
                    className={styles.quickTaskChip}
                    disabled={props.disabled}
                    onClick={() => setValue(item)}
                  >
                    {item}
                  </button>
                ))}
              </div>
            </>
          ),
        },
        { key: 'repeat', label: 'Lặp lại', type: 'select', required: true, full: true, options: REPEAT_OPTIONS },
        { key: 'onceDate', label: 'Ngày làm', type: 'date', required: true, min: editing ? undefined : today, visible: values => values.repeat === 'ONCE' },
        { key: 'toDate', label: 'Lặp mỗi ngày đến', type: 'date', required: true, min: start, visible: values => values.repeat === 'UNTIL',
          hint: `Bắt đầu từ ${formatDay(start)}.` },
        { key: 'fromDate', label: 'Từ ngày', type: 'date', required: true, min: editing ? undefined : today, visible: values => values.repeat === 'RANGE' },
        { key: 'toDate', label: 'Đến ngày', type: 'date', required: true, min: today, visible: values => values.repeat === 'RANGE' },
        { key: 'note', label: 'Ghi chú', type: 'textarea', full: true, placeholder: 'Hướng dẫn thêm cho công nhân' },
      ],
      validate: values => ({
        taskTitle: values.taskTitle.trim().length > 200 ? 'Tên công việc không quá 200 ký tự.' : undefined,
        toDate: values.repeat === 'UNTIL' && values.toDate && values.toDate < start ? `Ngày lặp đến phải từ ${formatDay(start)} trở đi.`
          : values.repeat === 'RANGE' && values.toDate && values.fromDate && values.toDate < values.fromDate ? 'Đến ngày phải từ ngày bắt đầu trở đi.' : undefined,
      }),
      onSubmit: async values => {
        const [startDate, endDate] = values.repeat === 'ONCE' ? [values.onceDate, null]
          : values.repeat === 'UNTIL' ? [start, values.toDate] : [values.fromDate, values.toDate];
        const body = { barnId: barn.barnId, assigneeId: Number(values.assigneeId), title: values.taskTitle.trim(), note: values.note.trim(),
          startDate, endDate, dueTime: values.dueTime || null };
        if (editing) await updateWorkTask(task.id, body); else await createWorkTask(body);
        return editing ? `Đã cập nhật việc "${body.title}".` : `Đã giao việc "${body.title}" cho ${barn.workers.find(worker => String(worker.id) === values.assigneeId)?.fullName}.`;
      },
    });
  };
  const removeTask = task => setModal({
    kind: 'form', title: 'Xóa việc được giao', danger: true, submitLabel: 'Xóa việc',
    warning: `Xóa việc "${task.title}" của ${task.assignee.fullName}, kể cả các ngày đã làm xong.`,
    initial: {}, fields: [],
    onSubmit: async () => { await deleteWorkTask(task.id); return `Đã xóa việc "${task.title}".`; },
  });

  return <>
    {board && (!onSummary || unassigned > 0) && <div className={styles.stats}>
      {!onSummary && <span><strong>{doneTasks}/{allTasks.length}</strong> việc giao đã xong · {formatDay(date)}</span>}
      {unassigned > 0 && <span className={styles.alert}>{unassigned} chuồng đang nuôi chưa có người phụ trách</span>}
    </div>}

    {board && state.error && <div role="alert"><p>{state.error}</p>
      <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setRevision(value => value + 1)}>Thử lại</button></div>}
    {loading && !board ? <p className={styles.state} role="status">Đang tải phân công...</p>
      : state.error && !board ? <div className={styles.state} role="alert"><p>{state.error}</p>
        <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setRevision(value => value + 1)}>Thử lại</button></div>
        : <div className={styles.layout}>
          {/* Lọc theo công nhân: chỉ ở sơ đồ khu; khi đã mở một khu / chuồng thì không cần nữa. */}
          {!area && <div className={styles.workerBar}>
            <span className={styles.workerLabel}><Users size={16} />Lọc theo công nhân</span>
            <div className={styles.workers} role="group" aria-label="Công nhân">
              <button type="button" aria-pressed={!workerFilter} className={`${styles.workerRow} ${!workerFilter ? styles.workerActive : ''}`}
                onClick={() => setWorkerFilter(null)} title={`${board.barns.length} chuồng`}>
                <strong>Tất cả</strong><small>{board.barns.length} chuồng</small>
              </button>
              {board.workers.map(worker => <button key={worker.id} type="button" aria-pressed={workerFilter === worker.id}
                className={`${styles.workerRow} ${workerFilter === worker.id ? styles.workerActive : ''}`} onClick={() => setWorkerFilter(worker.id)}
                title={`${worker.fullName}: ${worker.barnCount} chuồng · việc giao ${worker.doneCount}/${worker.taskCount}`}>
                <span className={styles.avatar}>{worker.fullName.trim().charAt(0).toUpperCase()}</span>
                <strong>{worker.fullName}</strong><small>{worker.barnCount} chuồng</small>
                {worker.taskCount > 0 && <em className={styles.workerTasks}>{worker.doneCount}/{worker.taskCount}</em>}
              </button>)}
            </div>
            {board.workers.length === 0 && <p className={styles.empty}>Chưa có tài khoản công nhân.</p>}
          </div>}

          {!area ? <div className={styles.areaMap} aria-label="Sơ đồ khu nuôi">
            {shownAreas.length === 0 ? <p className={styles.state}>Công nhân này chưa phụ trách chuồng nào.</p> : shownAreas.map(item => <section
              key={item.areaId} className={styles.areaCard} aria-label={`Khu ${item.areaName}`}>
              <button type="button" className={styles.areaHead} onClick={() => setFocus({ areaId: item.areaId, barnId: null })} aria-label={`Mở khu ${item.areaName}`}>
                <span className={styles.areaIcon}><MapPinned size={20} /></span>
                <span className={styles.areaTitle}><strong>{item.areaName}</strong>
                  <small>{item.barns.length} chuồng · {formatAmount(item.headcount)} con đang nuôi</small></span>
                <ChevronRight size={20} className={styles.areaChevron} />
              </button>
              <div className={styles.plan}>{item.barns.map(barn => {
                const status = barnState(barn);
                const names = barn.workers.map(worker => worker.fullName).join(', ');
                return <button key={barn.barnId} type="button" className={`${styles.tile} ${styles[`tile_${status}`]} ${ofWorker(barn) ? '' : styles.tileDim}`}
                  onClick={() => setFocus({ areaId: item.areaId, barnId: barn.barnId })} aria-label={`Mở chuồng ${barn.barnName}`}
                  title={`${barn.barnName}: ${STATE_LABELS[status]}${names ? ` · ${names}` : ''}`}>
                  <span className={styles.tileName}>{barn.barnName}</span>
                  <span className={styles.tileWorkers}>{barn.workers.length ? barn.workers.map(worker => givenName(worker.fullName)).join(', ') : 'Chưa có người'}</span>
                  <span className={styles.tileFoot}>
                    <span className={styles.tileCount}>{barn.workers.length > 0 && `${barn.workers.length} người`}</span>
                    {barn.tasks.length > 0 && <span className={styles.tileTasks}>{barn.tasks.filter(task => task.done).length}/{barn.tasks.length}</span>}
                  </span>
                </button>;
              })}</div>
              <div className={styles.areaFoot}>
                <span>{item.unassigned > 0 && <em>{item.unassigned} chuồng chưa có người phụ trách</em>}</span>
                <span className={styles.areaStats}>việc giao {item.doneCount}/{item.taskCount}</span>
              </div>
            </section>)}
            <p className={styles.legend}>
              {Object.entries(STATE_LABELS).map(([key, label]) => <span key={key}><i className={styles[`tile_${key}`]} />{label}</span>)}
            </p>
          </div> : <div className={styles.areaView}>
          <div className={styles.areaBar}>
            <button type="button" className={styles.ghost} onClick={() => setFocus({ areaId: null, barnId: null })}><ArrowLeft size={16} />Sơ đồ khu</button>
            <h3>{area.areaName}{focusBarn && ` › ${focusBarn.barnName}`}</h3>
            <small>{area.barns.length} chuồng · việc giao {area.doneCount}/{area.taskCount}</small>
          </div>
          {/* Chuyển nhanh giữa các chuồng trong khu, hoặc xem cả khu. */}
          <div className={styles.barnSwitch} role="tablist" aria-label={`Chuồng trong ${area.areaName}`}>
            <button type="button" role="tab" aria-selected={!focusBarn} className={!focusBarn ? styles.switchActive : ''}
              onClick={() => setFocus({ areaId: area.areaId, barnId: null })}>Cả khu ({area.barns.length})</button>
            {area.barns.map(barn => {
              const status = barnState(barn);
              return <button key={barn.barnId} type="button" role="tab" aria-selected={focusBarn?.barnId === barn.barnId}
                className={focusBarn?.barnId === barn.barnId ? styles.switchActive : ''} title={STATE_LABELS[status]}
                onClick={() => setFocus({ areaId: area.areaId, barnId: barn.barnId })}>
                <i className={styles[`tile_${status}`]} />{barn.barnName}
                {barn.tasks.length > 0 && <small>{barn.tasks.filter(task => task.done).length}/{barn.tasks.length}</small>}
              </button>;
            })}
          </div>
          <div className={`${styles.barns} ${focusBarn ? styles.barnsSingle : ''}`}>
            {barns.length === 0 ? <p className={styles.state}>Công nhân này không phụ trách chuồng nào trong khu.</p> : barns.map(barn => <section key={barn.barnId} className={`${styles.barn} ${focusBarn ? styles.book : ''}`}
              aria-label={`Phân công ${barn.barnName}`}>
              {/* Một chuồng đang mở: vẽ như cuốn sổ mở đôi, trang trái là chuồng và người phụ trách, trang phải là việc giao trong ngày. */}
              <div className={`${styles.page} ${styles.pageLeft}`}>
              <span className={styles.bookKicker}>Sổ giao việc</span>
              <header className={styles.barnHead}>
                <span className={styles.barnIcon}><Warehouse size={18} /></span>
                <div className={styles.barnTitle}>
                  <h3>{barn.barnName}</h3>
                  <small>{barn.areaName} · {barn.activeCycleId ? `đang nuôi ${formatAmount(barn.headcount)} con` : 'chưa có lứa nuôi'}</small>
                </div>
              </header>

              {/* Nút Phân công đứng cạnh danh sách người phụ trách, là thứ nó thay đổi. */}
              <div className={styles.assignees}>
                <div className={styles.assigneeHead}>
                  <span className={styles.label}>Phụ trách</span>
                  <button type="button" className={styles.ghost} disabled={loading || Boolean(state.error)} onClick={() => setModal({ kind: 'workers', barn })} aria-label={`Phân công ${barn.barnName}`}>
                    <UserCog size={16} />Phân công</button>
                </div>
                <div className={styles.assigneeList}>
                  {barn.workers.length === 0 ? <span className={styles.none}>Chưa có ai</span>
                    : barn.workers.map(worker => <span key={worker.id} className={styles.chip}>{worker.fullName}</span>)}
                </div>
              </div>
              <div className={styles.routineBox} aria-label={`Việc hằng ngày mặc định ${barn.barnName}`}>
                <div className={styles.routineHead}>
                  <span className={styles.label}>Việc hằng ngày mặc định (cả lứa)</span>
                  <button
                    type="button"
                    className={styles.ghost}
                    disabled={loading || Boolean(state.error)}
                    aria-label={`Cài đặt việc hằng ngày ${barn.barnName}`}
                    onClick={() => setModal({ kind: 'routineSettings', barn })}
                  >
                    <Settings size={15} />Cài đặt
                  </button>
                </div>
                <div className={styles.routineChips}>
                  {(() => {
                    const activeCodes = Array.isArray(barn.routineTaskCodes) ? barn.routineTaskCodes : DEFAULT_ROUTINE_CODES;
                    const coreCodes = new Set(ROUTINE_PRESETS.map(p => p.code));
                    const items = [
                      ...ROUTINE_PRESETS,
                      ...activeCodes.filter(code => !coreCodes.has(code)).map(code => ({ code, title: routineTaskTitle(code) })),
                    ];
                    return items.map(preset => {
                      const enabled = activeCodes.includes(preset.code);
                      return (
                        <button
                          key={preset.code}
                          type="button"
                          aria-pressed={enabled}
                          disabled={loading || Boolean(state.error) || routineBusyBarnId === barn.barnId}
                          className={`${styles.routineChip} ${enabled ? styles.routineChipOn : ''}`}
                          onClick={() => toggleRoutinePreset(barn, preset.code)}
                        >
                          {enabled ? <CheckCircle2 size={14} /> : <Circle size={14} />}
                          <span>{preset.title}</span>
                        </button>
                      );
                    });
                  })()}
                </div>
              </div>
              <p className={styles.bookStat}>
                <strong>{barn.tasks.filter(task => task.done).length}/{barn.tasks.length}</strong> việc đã xong
                <span>Ngày {formatDay(displayedDate)}</span>
              </p>
              {focusBarn && onDateChange && <button type="button" className={`${styles.pageTurn} ${styles.pagePrevious}`}
                aria-label="Lật sổ về ngày trước" title={formatDay(addDaysIso(date, -1))}
                onClick={() => onDateChange(addDaysIso(date, -1))}>
                <ChevronLeft size={22} />
              </button>}
              </div>
              <div className={`${styles.page} ${styles.pageRight}`}>
              {loading && <span className={styles.pageLoading} role="status">Đang lật trang...</span>}

              <div className={styles.taskHead}>
                <span className={styles.label}>Việc giao ngày {formatDay(displayedDate)}</span>
                <button type="button" className={`farmshift-btn ${styles.primary}`} disabled={loading || Boolean(state.error)} onClick={() => openTask(barn)} aria-label={`Giao việc ${barn.barnName}`}>
                  <Plus size={16} />Giao việc</button>
              </div>
              {barn.tasks.length === 0 ? <p className={styles.noTask}>Chưa giao việc nào cho ngày này.</p>
                : <ul className={styles.tasks}>{barn.tasks.map(task => <li key={task.id} className={task.done ? styles.taskDone : ''}>
                  {task.done ? <CheckCircle2 size={20} className={styles.doneIcon} /> : <Circle size={20} className={styles.todoIcon} />}
                  <div className={styles.taskInfo}>
                    <strong>{task.title}</strong>
                    <small>
                      {task.dueTime && <><Clock size={13} /> {time(task.dueTime)} · </>}{task.assignee.fullName}
                      {task.endDate !== task.startDate && ` · lặp ${formatDay(task.startDate)} – ${formatDay(task.endDate)}`}
                      {task.done ? (() => {
                        const d = new Date(task.done.doneAt);
                        if (Number.isNaN(d.getTime())) return '';
                        const p = n => String(n).padStart(2, '0');
                        return ` · xong lúc ${p(d.getHours())}:${p(d.getMinutes())} ${p(d.getDate())}/${p(d.getMonth() + 1)}/${d.getFullYear()}`;
                      })() : ''}
                    </small>
                    {task.note && <small className={styles.note}>{task.note}</small>}
                  </div>
                  <div className={styles.taskActions}>
                    <button type="button" className={styles.icon} disabled={loading || Boolean(state.error)} aria-label={`Sửa việc ${task.title}`} onClick={() => openTask(barn, task)}><Pencil size={15} /></button>
                    <button type="button" className={`${styles.icon} ${styles.danger}`} disabled={loading || Boolean(state.error)} aria-label={`Xóa việc ${task.title}`} onClick={() => removeTask(task)}><Trash2 size={15} /></button>
                  </div>
                </li>)}</ul>}
              {focusBarn && onDateChange && <button type="button" className={`${styles.pageTurn} ${styles.pageNext}`}
                aria-label="Lật sổ sang ngày sau" title={formatDay(addDaysIso(date, 1))}
                onClick={() => onDateChange(addDaysIso(date, 1))}>
                <ChevronRight size={22} />
              </button>}
              </div>
            </section>)}
          </div>
          </div>}
        </div>}

    {modal?.kind === 'workers' && <BarnWorkersDialog barn={modal.barn} workers={board.workers} onClose={() => setModal(null)} onSaved={done} />}
    {modal?.kind === 'routineSettings' && (
      <RoutineTasksSettingsDialog
        barnId={modal.barn.barnId}
        barnName={modal.barn.barnName}
        initialCodes={Array.isArray(modal.barn.routineTaskCodes) ? modal.barn.routineTaskCodes : DEFAULT_ROUTINE_CODES}
        onClose={() => setModal(null)}
        onSaved={() => done(`Đã cập nhật công việc hằng ngày mặc định cho ${modal.barn.barnName}.`)}
      />
    )}
    {modal?.kind === 'form' && <FormDialog key={modal.title} {...modal} onClose={() => setModal(null)} onDone={done} />}
  </>;
}
