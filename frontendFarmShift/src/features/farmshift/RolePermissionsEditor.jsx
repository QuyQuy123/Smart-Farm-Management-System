import { useEffect, useMemo, useState } from 'react';
import { Check, ChevronDown, History, LockKeyhole, RotateCcw, Save, Search, ShieldCheck } from 'lucide-react';
import { getPermissionHistory, getRolePermissions, saveRolePermissions } from '../../services/rolePermissionService';
import { usePermissions } from '../../hooks/usePermissions';
import styles from './RolePermissionsEditor.module.css';

const ROLE_NAMES = { ROLE_ACCOUNTANT: 'Kế toán', ROLE_FARM_WORKER: 'Công nhân' };
// Presentation groups reuse the existing API keys; hidden permissions remain in the draft.
const DISPLAY_GROUPS = [
  ['Khu nuôi, Chuồng & Lứa nuôi', [
    ['Xem bảng tin tổng quan', ['dashboard.view']],
    ['Xem khu nuôi, chuồng và lứa nuôi', ['farm.view']],
    ['Thêm, sửa, xóa khu nuôi và chuồng', ['farm.manage']],
  ]],
  ['Việc hôm nay & Ghi nhật ký', [
    ['Xem nhật kí', ['journal.view']],
    ['Ghi nhật kí', ['journal.write']],
  ]],
  ['Kho hàng hóa & Xuất nhập nội bộ', [
    ['Xem số lượng tồn kho', ['inventory.view']],
    ['Thêm, sửa, xóa hàng hóa', ['inventory.manage']],
    ['Xuất nhập nội bộ', ['stock.view', 'stock.create', 'stock.cancel']],
  ]],
  ['Hóa đơn mua hàng & Bán hàng', [
    ['Xem hóa đơn (mua hàng và bán hàng)', ['purchase.view', 'sales.view']],
    ['Tạo và chỉnh sửa hóa đơn (mua hàng và bán hàng)', ['purchase.create', 'purchase.edit', 'sales.create', 'sales.edit']],
  ]],
  ['Thiết bị IoT & Camera chuồng', [['Xem IOT', ['iot.view']]]],
  ['Báo cáo & Phân tích', [['Xem báo cáo', ['reports.view']]]],
];
const isEnabled = (permission, values) => permission.keys.every(key => values[key]);

export function changePermission(values, key, checked, catalog) {
  const next = { ...values, [key]: checked };
  if (checked) {
    const enable = id => { next[id] = true; catalog.find(p => p.key === id)?.requires.forEach(enable); };
    enable(key);
  } else {
    let changed;
    do {
      changed = false;
      catalog.forEach(p => { if (next[p.key] && p.requires.some(id => !next[id])) { next[p.key] = false; changed = true; } });
    } while (changed);
  }
  return next;
}
export function RolePermissionsEditor({ counts = {} }) {
  const { refreshPermissions } = usePermissions();
  const [config, setConfig] = useState(null), [role, setRole] = useState('ROLE_ACCOUNTANT');
  const [draft, setDraft] = useState({}), [query, setQuery] = useState('');
  const [loading, setLoading] = useState(true), [saving, setSaving] = useState(false);
  const [error, setError] = useState(''), [message, setMessage] = useState('');
  const [history, setHistory] = useState(null), [historyError, setHistoryError] = useState('');
  const [historyOpen, setHistoryOpen] = useState(false), [resetPrompt, setResetPrompt] = useState(false);
  async function load() {
    setLoading(true); setError('');
    try { const result = await getRolePermissions(); setConfig(result); setDraft(result.roles.find(p => p.role === role).permissions); }
    catch { setError('Không tải được cấu hình phân quyền. Vui lòng thử lại.'); }
    finally { setLoading(false); }
  }
  useEffect(() => { load(); }, []);
  const current = config?.roles.find(p => p.role === role);
  const dirty = current && Object.keys(draft).some(key => draft[key] !== current.permissions[key]);
  const changes = current ? Object.keys(draft).filter(key => draft[key] !== current.permissions[key]).length : 0;
  const displayGroups = useMemo(() => {
    const available = new Set((config?.catalog || []).map(permission => permission.key));
    return DISPLAY_GROUPS.map(([group, items]) => [group, items
      .map(([label, keys]) => ({ key: keys[0], keys, label }))
      .filter(permission => permission.keys.every(key => available.has(key)))
    ]).filter(([, permissions]) => permissions.length);
  }, [config]);
  const groups = useMemo(() => {
    const search = query.trim().toLocaleLowerCase('vi');
    return displayGroups.map(([group, permissions]) => [group, permissions.filter(permission =>
      permission.label.toLocaleLowerCase('vi').includes(search) || group.toLocaleLowerCase('vi').includes(search)
    )]).filter(([, permissions]) => permissions.length);
  }, [displayGroups, query]);
  const displayedPermissions = displayGroups.flatMap(([, permissions]) => permissions);
  function selectRole(nextRole) {
    if (nextRole === role) return;
    setRole(nextRole); setDraft(config.roles.find(p => p.role === nextRole).permissions);
    setMessage(''); setError(''); setResetPrompt(false);
  }
  async function save(event) {
    event.preventDefault(); if (saving || !dirty) return;
    setSaving(true); setError(''); setMessage('');
    try {
      const result = await saveRolePermissions(role, { version: current.version, permissions: draft });
      setConfig(previous => ({ ...previous, roles: previous.roles.map(p => p.role === role ? result : p) }));
      setDraft(result.permissions); setHistory(null);
      setMessage(`Đã cập nhật quyền ${ROLE_NAMES[role]}. Quyền mới áp dụng cho tất cả tài khoản thuộc vai trò này.`);
      await refreshPermissions?.();
    } catch (err) {
      setError(err?.response?.status === 409 ? 'Có người vừa thay đổi cấu hình. Hãy sao lưu lựa chọn nếu cần, rồi bấm Tải lại cấu hình để cập nhật.' : 'Chưa lưu được phân quyền. Các lựa chọn vẫn được giữ để bạn thử lại.');
    } finally { setSaving(false); }
  }
  function toggleHistory() { setHistoryOpen(value => !value); }
  useEffect(() => {
    if (!historyOpen || history !== null) return undefined;
    let active = true;
    setHistoryError('');
    getPermissionHistory().then(result => { if (active) setHistory(result); })
      .catch(() => { if (active) setHistoryError('Không tải được lịch sử thay đổi.'); });
    return () => { active = false; };
  }, [historyOpen, history]);

  if (loading) return <div className={styles.state} role="status">Đang tải cấu hình phân quyền...</div>;
  if (!config) return <div className={styles.state}><p role="alert">{error}</p><button className="farmshift-btn farmshift-btn-mint" onClick={load}>Thử lại</button></div>;
  return <section className={styles.editor} aria-label="Chỉnh sửa phân quyền">
    <div className={styles.heading}><div><h3><ShieldCheck size={19} />Quyền theo vai trò</h3><p>Chọn vai trò và bật các thao tác được phép thực hiện.</p></div><span className={styles.ownerNote}><LockKeyhole size={14} />Chủ trang trại luôn có toàn quyền</span></div>
    <div className={styles.rolePicker} role="group" aria-label="Vai trò cần chỉnh sửa">{Object.entries(ROLE_NAMES).map(([key, label]) => <button key={key} type="button" aria-label={`${label}${counts[key] != null ? ` ${counts[key]} tài khoản` : ''}`} aria-pressed={role === key} disabled={saving || (dirty && role !== key)} className={role === key ? styles.selected : ''} onClick={() => selectRole(key)}><span>{label}</span>{counts[key] != null && <small>{counts[key]} tài khoản</small>}{role === key && <Check size={17} />}</button>)}</div>
    <div className={styles.scopeNote}>Quyền áp dụng cho toàn bộ tài khoản <strong>{ROLE_NAMES[role]}</strong>. Phạm vi khu/chuồng và các điều kiện nghiệp vụ vẫn được giữ nguyên.</div>
    <form onSubmit={save}>
      <div className={styles.toolbar}><label className={styles.search}><Search size={17} /><input aria-label="Tìm quyền" value={query} onChange={e => setQuery(e.target.value)} placeholder="Tìm quyền hoặc nhóm nghiệp vụ..." /></label><span>{displayedPermissions.filter(permission => isEnabled(permission, draft)).length}/{displayedPermissions.length} quyền đang bật</span></div>
      <div className={styles.groups}>{groups.map(([group, permissions]) => <details key={group} className={styles.group}><summary><span>{group}</span><small>{permissions.filter(p => isEnabled(p, draft)).length}/{permissions.length}</small><ChevronDown size={17} /></summary><div>{permissions.map(permission => <label className={`${styles.permission} ${isEnabled(permission, draft) ? styles.enabled : ''}`} key={permission.key}><span>{permission.label}</span><input type="checkbox" aria-label={permission.label} checked={Boolean(isEnabled(permission, draft))} disabled={saving} onChange={e => { setDraft(previous => permission.keys.reduce((values, key) => changePermission(values, key, e.target.checked, config.catalog), previous)); setMessage(''); setResetPrompt(false); }} /></label>)}</div></details>)}{!groups.length && <p className={styles.state}>Không tìm thấy quyền phù hợp.</p>}</div>
      {error && <div className={styles.error} role="alert">{error}<button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={saving} onClick={load}>Tải lại cấu hình</button></div>}
      {message && <p className={styles.success} role="status"><Check size={17} />{message}</p>}
      {resetPrompt && <div className={styles.resetPrompt}><span>Khôi phục quyền mặc định cho {ROLE_NAMES[role]}? Thay đổi chỉ áp dụng sau khi bấm Lưu.</span><button type="button" className="farmshift-btn farmshift-btn-mint" onClick={() => { setDraft({ ...current.defaults }); setResetPrompt(false); setMessage(''); }}>Khôi phục</button><button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setResetPrompt(false)}>Bỏ qua</button></div>}
      <footer className={styles.footer}><button type="button" className={styles.reset} disabled={saving} onClick={() => setResetPrompt(true)}><RotateCcw size={15} />Khôi phục mặc định</button><span aria-live="polite">{dirty ? `${changes} quyền đã thay đổi, chưa lưu` : 'Cấu hình đã đồng bộ'}</span><div><button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={!dirty || saving} onClick={() => { setDraft({ ...current.permissions }); setError(''); setResetPrompt(false); }}>Hủy thay đổi</button><button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={!dirty || saving} aria-busy={saving}><Save size={16} />{saving ? 'Đang lưu...' : 'Lưu phân quyền'}</button></div></footer>
    </form>
    <button type="button" className={styles.historyButton} aria-expanded={historyOpen} onClick={toggleHistory}><History size={16} />Lịch sử thay đổi<ChevronDown size={16} /></button>
    {historyOpen && <div className={styles.history}>{historyError ? <p role="alert">{historyError}</p> : history === null ? <p role="status">Đang tải lịch sử...</p> : !history.length ? <p>Chưa có thay đổi phân quyền.</p> : history.map(entry => { const before = JSON.parse(entry.beforeJson), after = JSON.parse(entry.afterJson); const keys = Object.keys(after).filter(key => before[key] !== after[key]); return <article key={entry.id}><strong>{ROLE_NAMES[entry.role]}</strong><span>{entry.changedBy} · {new Date(entry.changedAt).toLocaleString('vi-VN')}</span><ul>{keys.map(key => <li key={key}>{after[key] ? 'Bật' : 'Tắt'}: {config.catalog.find(p => p.key === key)?.label || key}</li>)}</ul></article>; })}</div>}
  </section>;
}
