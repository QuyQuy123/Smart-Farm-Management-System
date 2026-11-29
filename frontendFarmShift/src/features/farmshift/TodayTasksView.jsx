import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AlertTriangle, ArrowLeft, ChevronLeft, ChevronRight, ChevronRight as Open, Clock, ListChecks, UserCog, Warehouse } from 'lucide-react';
import { FarmShiftLayout } from '../../layouts/FarmShiftLayout';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import { getFarmDailyPlan } from '../../services/dailyPlanService';
import { DailyPlanCard } from './DailyPlanCard';
import { RoutineTasksSettingsDialog } from './RoutineTasksSettingsDialog';
import { useDailyPlanActions } from './useDailyPlanActions';
import { WorkAssignmentPanel } from './WorkAssignmentView';
import { MealScheduleDialog } from './MealScheduleDialog';
import { addDaysIso, apiErrorMessage, formatAmount, formatDay, isTaskOverdue, todayIso } from './farmAreaOptions';
import styles from './TodayTasksView.module.css';
import { dataCache } from '../../services/dataCache';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';

const ageText = plan => {
  const ages = [...new Set(plan.flocks.map(flock => flock.ageDays))].sort((a, b) => a - b);
  return ages.length ? `ngày tuổi ${ages.length > 1 ? `${ages[0]}–${ages[ages.length - 1]}` : ages[0]}` : '';
};

/**
 * Việc hôm nay: trước hết là danh sách chuồng đang nuôi với tiến độ trong ngày; bấm vào chuồng để mở phiếu việc của chuồng đó
 * (định mức chương trình nuôi × số con còn lại). Công nhân chỉ bấm "Xong"; hệ thống tự trừ kho và ghi chi phí.
 * Chuồng đang mở nằm trên URL (?cycle=) để quay lại / chia sẻ được.
 * Chủ trại có thêm tab "Phân công" (?view=assign): công nhân phụ trách chuồng và việc giao hằng ngày, xem được cả ngày tới.
 */
export const TodayTasksView = () => {
  const { user } = useAuth();
  const { showToast } = useNotification();
  const [searchParams, setSearchParams] = useSearchParams();
  const today = todayIso();
  const [date, setDate] = useState(today);
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), 30000);
    return () => clearInterval(timer);
  }, []);
  const [hideDone, setHideDone] = useState(false);
  const [mealSchedule, setMealSchedule] = useState(false);
  const [routineModalPlan, setRoutineModalPlan] = useState(null);
  const [assignSummary, setAssignSummary] = useState(null);
  const [revision, setRevision] = useState(0);
  const cachedPlans = dataCache.peek(`/daily-plan?date=${today}`) || dataCache.peek('/daily-plan') || dataCache.peek(`/daily-plans/farm?date=${today}`) || dataCache.peek('/daily-plans/farm');
  const [state, setState] = useState(() => ({
    key: cachedPlans ? `${today}:0` : null,
    plans: Array.isArray(cachedPlans) ? cachedPlans : [],
    error: ''
  }));
  const requestKey = `${date}:${revision}`;
  const openCycle = searchParams.get('cycle');
  const isOwner = user?.role === 'ROLE_FARM_OWNER';
  const assigning = isOwner && searchParams.get('view') === 'assign';
  const switchView = view => {
    setSearchParams(view === 'assign' ? { view: 'assign' } : {});
  };

  useEffect(() => {
    if (assigning) return undefined;
    let cancelled = false;
    getFarmDailyPlan(date)
      .then(plans => {
        if (!cancelled) {
          const list = Array.isArray(plans) ? plans : [];
          setState({ key: requestKey, plans: list, error: '' });
          dataCache.set(`/daily-plans/farm?date=${date}`, list);
        }
      })
      .catch(error => { if (!cancelled) setState({ key: requestKey, plans: [], error: apiErrorMessage(error) }); });
    return () => { cancelled = true; };
  }, [date, requestKey, assigning]);

  // Lắng nghe sự kiện toàn cục khi Trợ lý AI thực thi thao tác để tự động cập nhật tiến độ
  useEffect(() => {
    const handleAiAction = (e) => {
      if (e.detail?.executed || e.detail?.uiCommand === 'REFRESH_DATA') {
        setRevision(r => r + 1);
      }
    };
    window.addEventListener('farmshift:ai-action', handleAiAction);
    return () => window.removeEventListener('farmshift:ai-action', handleAiAction);
  }, []);

  useRealtimeRefresh(
    ['/today-tasks', '/daily-plan', '/daily-plans', '/work-tasks', '/work-assignments', '/cycles', '/flocks', '/barns', '/barn-responsibilities', '/inventory-items'],
    () => setRevision(r => r + 1)
  );

  const { busyKey, confirm, undo, confirmAssigned, undoAssigned, toggleRoutine } = useDailyPlanActions(updated =>
    setState(current => ({ ...current, plans: current.plans.map(plan => (plan.cycleId === updated.cycleId ? updated : plan)) })));
  const loading = state.key === null || !state.key.startsWith(`${date}:`);
  // Đếm cả việc theo chương trình, việc được giao và việc hằng ngày mặc định của chuồng.
  const count = plan => plan.tasks.length + (plan.assignedTasks || []).length + (plan.routineTasks || []).length;
  const doneOf = plan => plan.doneCount + (plan.assignedTasks || []).filter(task => task.done).length + (plan.routineTasks || []).filter(task => task.done).length;
  const overdueOf = plan => [...plan.tasks, ...(plan.assignedTasks || []), ...(plan.routineTasks || [])]
    .filter(task => isTaskOverdue(plan.date, task, now)).length;
  const tasks = state.plans.reduce((sum, plan) => sum + count(plan), 0);
  const done = state.plans.reduce((sum, plan) => sum + doneOf(plan), 0);
  const opened = state.plans.find(plan => String(plan.cycleId) === openCycle);
  const open = cycleId => {
    setSearchParams(cycleId ? { cycle: String(cycleId) } : {});
    if (typeof window.scrollTo === 'function' && !navigator.userAgent.includes('jsdom')) window.scrollTo({ top: 0 });
  };

  return <FarmShiftLayout pageTitle="Việc hôm nay" breadcrumbTitle={opened ? opened.barnName : 'Việc hôm nay'}
    breadcrumbs={[{ label: 'Quản lý khu nuôi', path: '/areas' }, ...(opened ? [{ label: 'Việc hôm nay', path: '/today-tasks' }] : [])]}>
    {/* Tab xem và chọn ngày chung một hàng cho gọn; tổng kết việc nằm bên phải. */}
    <div className={styles.toolbar}>
      <div className={styles.toolbarLeft}>
      {isOwner && <div className={styles.viewTabs} role="tablist" aria-label="Việc hôm nay">
        <button type="button" role="tab" aria-selected={!assigning} className={!assigning ? styles.viewActive : ''} onClick={() => switchView('tasks')}>
          <ListChecks size={18} />Việc hôm nay</button>
        <button type="button" role="tab" aria-selected={assigning} className={assigning ? styles.viewActive : ''} onClick={() => switchView('assign')}>
          <UserCog size={18} />Phân công</button>
      </div>}
      <div className={styles.dateNav}>
        <button type="button" className={styles.navButton} aria-label="Ngày trước" onClick={() => setDate(addDaysIso(date, -1))}><ChevronLeft size={18} /></button>
        <input type="date" aria-label="Ngày làm việc" className="farmshift-form-control" value={date}
          onChange={event => event.target.value && setDate(event.target.value)} />
        <button type="button" className={styles.navButton} aria-label="Ngày sau" onClick={() => setDate(addDaysIso(date, 1))}><ChevronRight size={18} /></button>
        {date !== today && <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setDate(today)}>Hôm nay</button>}
        {isOwner && !assigning && <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setMealSchedule(true)}>
          <Clock size={16} />Giờ cho ăn</button>}
      </div>
      </div>
      {assigning && assignSummary && <div className={styles.summary}>
        <UserCog size={18} />
        <span><strong>{assignSummary.done}/{assignSummary.total}</strong> việc giao đã xong · {formatDay(date)}</span>
      </div>}
      {!assigning && <div className={styles.summary}>
        <ListChecks size={18} />
        <span><strong>{done}/{tasks}</strong> việc đã xong · {state.plans.length} chuồng · {formatDay(date)}</span>
        {opened && <label className={styles.toggle}><input type="checkbox" checked={hideDone} onChange={event => setHideDone(event.target.checked)} />Ẩn việc đã xong</label>}
      </div>}
    </div>

    {mealSchedule && <MealScheduleDialog onClose={() => setMealSchedule(false)}
      onSaved={() => { setMealSchedule(false); setRevision(value => value + 1); }} />}
    {routineModalPlan && (
      <RoutineTasksSettingsDialog
        barnId={routineModalPlan.barnId}
        barnName={routineModalPlan.barnName}
        initialCodes={(routineModalPlan.routineTasks || []).map(item => item.code)}
        onClose={() => setRoutineModalPlan(null)}
        onSaved={() => {
          const barnName = routineModalPlan.barnName;
          setRoutineModalPlan(null);
          showToast(`Đã cập nhật công việc hằng ngày cho ${barnName}.`, 'success');
          setRevision(value => value + 1);
        }}
      />
    )}
    {assigning ? <WorkAssignmentPanel date={date} onDateChange={setDate} onSummary={setAssignSummary} /> : loading ? <p className={styles.state} role="status">Đang tải phiếu việc...</p>
      : state.error ? <div className={styles.state} role="alert"><p>{state.error}</p>
        <button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setRevision(value => value + 1)}>Thử lại</button></div>
        : opened ? <div className={styles.detail}>
          <button type="button" className={styles.back} onClick={() => open(null)}><ArrowLeft size={16} />Tất cả chuồng</button>
          <DailyPlanCard plan={opened} userEmail={user?.email} role={user?.role} busyKey={busyKey} onConfirm={confirm} onUndo={undo}
            onConfirmAssigned={confirmAssigned} onUndoAssigned={undoAssigned} onToggleRoutine={toggleRoutine}
            onConfigureRoutine={isOwner ? plan => setRoutineModalPlan(plan) : undefined} hideDone={hideDone} />
        </div>
          : state.plans.length === 0 ? <p className={styles.state}>{user?.role === 'ROLE_FARM_WORKER'
            ? 'Bạn chưa được phân công chuồng nào đang nuôi. Liên hệ chủ trại để được phân công.'
            : `Không có chuồng nào đang nuôi theo chương trình trong ngày ${formatDay(date)}.`}</p>
            : <div className={styles.grid}>
              {state.plans.map(plan => {
                const total = count(plan);
                const finished = doneOf(plan);
                const percent = total ? Math.round((finished / total) * 100) : 0;
                const left = total - finished;
                return <button key={plan.cycleId} type="button" className={`${styles.barn} ${total && left === 0 ? styles.barnDone : ''}`}
                  onClick={() => open(plan.cycleId)} aria-label={`Mở việc chuồng ${plan.barnName}`}>
                  <span className={styles.barnHead}>
                    <span className={styles.barnIcon}><Warehouse size={18} /></span>
                    <span className={styles.barnName}><strong>{plan.barnName}</strong><small>{plan.areaName}</small></span>
                    <Open size={18} className={styles.chevron} />
                  </span>
                  <span className={styles.barnMeta}>{formatAmount(plan.headcount)} con · {ageText(plan)}{plan.flocks.length > 1 ? ` · ${plan.flocks.length} đàn` : ''}</span>
                  <span className={styles.barnProgress}>
                    <strong>{finished}/{total}</strong> việc
                    <span className={styles.barnStatus}>{total === 0 ? 'Không có việc' : left === 0 ? 'Đã xong' : `Còn ${left} việc`}</span>
                  </span>
                  <span className={styles.bar}><i style={{ width: `${percent}%` }} /></span>
                  {overdueOf(plan) > 0 && <span className={styles.overdue}><AlertTriangle size={14} />{overdueOf(plan)} việc quá hạn</span>}
                  {plan.warnings.length > 0 && <span className={styles.barnWarn}><AlertTriangle size={14} />{plan.warnings.length} cảnh báo</span>}
                </button>;
              })}
            </div>}
  </FarmShiftLayout>;
};
