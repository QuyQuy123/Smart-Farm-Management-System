import { useEffect, useMemo, useState } from 'react';
import { Check, ChevronDown, History, LockKeyhole, RotateCcw, Save, Search, ShieldCheck } from 'lucide-react';
import { getPermissionHistory, getRolePermissions, saveRolePermissions } from '../../services/rolePermissionService';
import { usePermissions } from '../../hooks/usePermissions';
import styles from './RolePermissionsEditor.module.css';

const ROLE_NAMES = { ROLE_ACCOUNTANT: 'Kế toán', ROLE_FARM_WORKER: 'Công nhân' };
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
  const groups = useMemo(() => {
    const result = new Map();
    (config?.catalog || []).forEach(permission => {
      if (!permission.label.toLocaleLowerCase('vi').includes(query.trim().toLocaleLowerCase('vi')) && !permission.group.toLocaleLowerCase('vi').includes(query.trim().toLocaleLowerCase('vi'))) return;
      if (!result.has(permission.group)) result.set(permission.group, []);
      result.get(permission.group).push(permission);
    });
    return [...result];
  }, [config, query]);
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
      <div className={styles.toolbar}><label className={styles.search}><Search size={17} /><input aria-label="Tìm quyền" value={query} onChange={e => setQuery(e.target.value)} placeholder="Tìm quyền hoặc nhóm nghiệp vụ..." /></label><span>{Object.values(draft).filter(Boolean).length}/{config.catalog.length} quyền đang bật</span></div>
      <div className={styles.groups}>{groups.map(([group, permissions]) => <details key={group} className={styles.group}><summary><span>{group}</span><small>{permissions.filter(p => draft[p.key]).length}/{permissions.length}</small><ChevronDown size={17} /></summary><div>{permissions.map(permission => <label className={`${styles.permission} ${draft[permission.key] ? styles.enabled : ''}`} key={permission.key}><span>{permission.label}{permission.requires.length > 0 && <small>Cần: {permission.requires.map(id => config.catalog.find(p => p.key === id)?.label).join('; ')}</small>}</span><input type="checkbox" aria-label={permission.label} checked={Boolean(draft[permission.key])} disabled={saving} onChange={e => { setDraft(previous => changePermission(previous, permission.key, e.target.checked, config.catalog)); setMessage(''); setResetPrompt(false); }} /></label>)}</div></details>)}{!groups.length && <p className={styles.state}>Không tìm thấy quyền phù hợp.</p>}</div>
      {error && <div className={styles.error} role="alert">{error}<button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={saving} onClick={load}>Tải lại cấu hình</button></div>}
      {message && <p className={styles.success} role="status"><Check size={17} />{message}</p>}
      {resetPrompt && <div className={styles.resetPrompt}><span>Khôi phục quyền mặc định cho {ROLE_NAMES[role]}? Thay đổi chỉ áp dụng sau khi bấm Lưu.</span><button type="button" className="farmshift-btn farmshift-btn-mint" onClick={() => { setDraft({ ...current.defaults }); setResetPrompt(false); setMessage(''); }}>Khôi phục</button><button type="button" className="farmshift-btn farmshift-btn-secondary" onClick={() => setResetPrompt(false)}>Bỏ qua</button></div>}
      <footer className={styles.footer}><button type="button" className={styles.reset} disabled={saving} onClick={() => setResetPrompt(true)}><RotateCcw size={15} />Khôi phục mặc định</button><span aria-live="polite">{dirty ? `${changes} quyền đã thay đổi, chưa lưu` : 'Cấu hình đã đồng bộ'}</span><div><button type="button" className="farmshift-btn farmshift-btn-secondary" disabled={!dirty || saving} onClick={() => { setDraft({ ...current.permissions }); setError(''); setResetPrompt(false); }}>Hủy thay đổi</button><button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={!dirty || saving} aria-busy={saving}><Save size={16} />{saving ? 'Đang lưu...' : 'Lưu phân quyền'}</button></div></footer>
    </form>
    <button type="button" className={styles.historyButton} aria-expanded={historyOpen} onClick={toggleHistory}><History size={16} />Lịch sử thay đổi<ChevronDown size={16} /></button>
    {historyOpen && <div className={styles.history}>{historyError ? <p role="alert">{historyError}</p> : history === null ? <p role="status">Đang tải lịch sử...</p> : !history.length ? <p>Chưa có thay đổi phân quyền.</p> : history.map(entry => { const before = JSON.parse(entry.beforeJson), after = JSON.parse(entry.afterJson); const keys = Object.keys(after).filter(key => before[key] !== after[key]); return <article key={entry.id}><strong>{ROLE_NAMES[entry.role]}</strong><span>{entry.changedBy} · {new Date(entry.changedAt).toLocaleString('vi-VN')}</span><ul>{keys.map(key => <li key={key}>{after[key] ? 'Bật' : 'Tắt'}: {config.catalog.find(p => p.key === key)?.label || key}</li>)}</ul></article>; })}</div>}
  </section>;
}
