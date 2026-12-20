import { dataCache } from '../../services/dataCache';
// src/features/farmshift/GeneralSettingsView.jsx
// Thiết lập chung & Phân quyền trang trại chuẩn FarmShift & DESIGN.md
import React, { useState, useEffect, useCallback } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  Save, BellRing, BellOff, Bell, Send, CheckCircle,
  Thermometer, CalendarClock, Receipt,
  ShieldCheck, Users, Calculator, Wrench, ArrowUpRight,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { useNotification } from '../../context/NotificationContext';
import { FarmShiftLayout } from '../../layouts/FarmShiftLayout';
import { getFarmInfo, saveFarmInfo } from '../../data/farmshiftMockData';
import { getFarm, updateFarm } from '../../services/farmService';
import { getEmployeeSummary } from '../../services/employeeService';
import { useRealtimeRefresh } from '../../hooks/useRealtimeRefresh';
import {
  DEFAULT_NOTIFICATION_PREFS,
  getNotificationPreferences,
  getPushStatus,
  isIosSafariNeedingInstall,
  isWebPushSupported,
  loadLocalNotificationPrefs,
  sendTestPushNotification,
  subscribeUserToPush,
  unsubscribeUserFromPush,
  updateNotificationPreferences,
} from '../../services/webPushClient';
import { BarnResponsibilities } from './BarnResponsibilities';
import { RolePermissionsEditor } from './RolePermissionsEditor';
import styles from './GeneralSettingsView.module.css';
import { toUserMessage } from '../../utils/userMessages';

const VALID_TABS = ['info', 'barn_roles', 'roles', 'notifications'];



const NOTIFICATION_TOGGLES = [
  {
    key: 'inAppEnabled',
    id: 'notif-in-app',
    icon: Bell,
    tone: 'teal',
    title: 'Thông báo trong ứng dụng (Chuông & Toast)',
    description: 'Chuông và thông báo nổi trên màn hình.',
    highlight: false,
    hideForWorker: false,
  },
  {
    key: 'iotAlertEnabled',
    id: 'notif-iot-alert',
    icon: Thermometer,
    tone: 'coral',
    title: 'Cảnh báo môi trường / Thiết bị IoT',
    description: 'Báo khi vượt ngưỡng đã cài trên thiết bị.',
    highlight: true,
    hideForWorker: false,
  },
  {
    key: 'taskVaccineReminderEnabled',
    id: 'notif-task-vaccine',
    icon: CalendarClock,
    tone: 'blue',
    title: 'Nhắc lịch tiêm phòng vắc-xin & Công việc',
    description: 'Nhắc lịch làm việc và tiêm phòng.',
    highlight: false,
    hideForWorker: false,
  },
  {
    key: 'debtReminderEnabled',
    id: 'notif-debt-overdue',
    icon: Receipt,
    tone: 'amber',
    title: 'Nhắc công nợ & Đến hạn thanh toán',
    description: 'Nhắc các khoản công nợ đến hạn.',
    highlight: false,
    hideForWorker: true,
  },
];

export const GeneralSettingsView = () => {
  const { user } = useAuth();
  const { showToast } = useNotification();
  const location = useLocation();
  const navigate = useNavigate();

  const canEditFarm = user?.role === 'ROLE_FARM_OWNER';
  const isWorker = user?.role === 'ROLE_FARM_WORKER';
  const isStandaloneNotificationsPage = !canEditFarm && location.pathname.includes('notifications');

  // Detect tab from URL path or search query
  const getInitialTab = () => {
    if (isStandaloneNotificationsPage) return 'notifications';
    const params = new URLSearchParams(location.search);
    const tabParam = params.get('tab');
    if (tabParam && VALID_TABS.includes(tabParam)) return tabParam;
    if (location.pathname.includes('notifications')) return 'notifications';
    return 'info';
  };

  const [farmInfo, setFarmInfo] = useState(() => dataCache.peek('/farm') || getFarmInfo(user));
  const [isLoadingFarm, setIsLoadingFarm] = useState(() => !isStandaloneNotificationsPage && dataCache.peek('/farm') === null);
  const [isSavingFarm, setIsSavingFarm] = useState(false);
  const [farmError, setFarmError] = useState('');

  useEffect(() => {
    if (isStandaloneNotificationsPage) return undefined;
    let cancelled = false;
    getFarm().then((farm) => {
      if (cancelled) return;
      if (farm) {
        setFarmInfo(farm);
        saveFarmInfo(farm);
      }
    }).catch(() => {
      if (!cancelled) setFarmError('Không tải được thông tin trang trại. Vui lòng tải lại trang để thử lại.');
    }).finally(() => {
      if (!cancelled) setIsLoadingFarm(false);
    });
    return () => { cancelled = true; };
  }, [isStandaloneNotificationsPage]);

  const [activeTab, setActiveTab] = useState(getInitialTab);
  const locKey = `${location.pathname}${location.search}`;
  const [prevLocKey, setPrevLocKey] = useState(locKey);
  if (locKey !== prevLocKey) {
    setPrevLocKey(locKey);
    setActiveTab(getInitialTab());
  }

  const [savedSuccess, setSavedSuccess] = useState(false);
  const [notifSaved, setNotifSaved] = useState(false);
  const [savingNotif, setSavingNotif] = useState(false);
  const [notifError, setNotifError] = useState('');

  // Role summary counts (Tab 3)
  const [roleSummary, setRoleSummary] = useState(null);
  const [roleRevision, setRoleRevision] = useState(0);

  const reloadRoleSummary = useCallback(() => {
    setRoleRevision((prev) => prev + 1);
  }, []);

  useRealtimeRefresh(
    ['/employees', '/users', '/accounts'],
    reloadRoleSummary,
    { enabled: canEditFarm && !isStandaloneNotificationsPage }
  );

  useEffect(() => {
    if (!canEditFarm || isStandaloneNotificationsPage || activeTab !== 'roles') return undefined;
    let cancelled = false;
    getEmployeeSummary()
      .then((summary) => {
        if (!cancelled && summary && typeof summary === 'object' && 'ownerCount' in summary) {
          setRoleSummary(summary);
        }
      })
      .catch(() => {});
    return () => { cancelled = true; };
  }, [canEditFarm, isStandaloneNotificationsPage, activeTab, roleRevision]);

  // Web Push device state (quản lý tập trung tại Tab Thông báo cá nhân & Cảnh báo)
  const [pushSubscribed, setPushSubscribed] = useState(false);
  const [pushDeviceCount, setPushDeviceCount] = useState(0);
  const [pushBusy, setPushBusy] = useState(false);
  const [pushFeedback, setPushFeedback] = useState({ text: '', isError: false });
  const pushSupported = isWebPushSupported();
  const showIosInstallHint = isIosSafariNeedingInstall();

  // Notifications preference state (đồng bộ DB + cache theo user?.email)
  const [prevNotifEmail, setPrevNotifEmail] = useState(user?.email);
  const [notifSettings, setNotifSettings] = useState(() => loadLocalNotificationPrefs(user?.email));
  if (user?.email !== prevNotifEmail) {
    setPrevNotifEmail(user?.email);
    setNotifSettings(loadLocalNotificationPrefs(user?.email));
    setNotifSaved(false);
    setNotifError('');
  }

  useEffect(() => {
    if (activeTab !== 'notifications') return undefined;
    let cancelled = false;
    getPushStatus()
      .then((status) => {
        if (cancelled || !status) return;
        const serverCount = Number(status.deviceCount || 0);
        const syncedOnServer = Boolean(status.hasActiveSubscription) || serverCount > 0;
        setPushSubscribed(Boolean(status.localSubscribed) && syncedOnServer);
        setPushDeviceCount(serverCount);
      })
      .catch(() => {});

    getNotificationPreferences(user?.email)
      .then((prefs) => {
        if (!cancelled && prefs) {
          setNotifSettings(prefs);
        }
      })
      .catch(() => {});

    return () => { cancelled = true; };
  }, [activeTab, user?.email]);

  const handleToggleWebPush = async () => {
    setPushBusy(true);
    setPushFeedback({ text: '', isError: false });
    try {
      if (pushSubscribed) {
        await unsubscribeUserFromPush();
        setPushSubscribed(false);
        setPushDeviceCount((c) => Math.max(0, c - 1));
        const msg = 'Đã tắt thông báo đẩy trên thiết bị này.';
        setPushFeedback({ text: msg, isError: false });
        showToast(msg, 'info');
      } else {
        await subscribeUserToPush();
        setPushSubscribed(true);
        setPushDeviceCount((c) => Math.max(1, c + 1));
        const msg = 'Đã bật thông báo đẩy về điện thoại thành công.';
        setPushFeedback({ text: msg, isError: false });
        showToast(msg, 'success');
      }
    } catch (err) {
      const msg = toUserMessage(err?.response?.data?.message || err?.message, 'Không thể cập nhật cài đặt thông báo đẩy.');
      setPushFeedback({ text: msg, isError: true });
      showToast(msg, 'warning');
    } finally {
      setPushBusy(false);
    }
  };

  const handleSendTestPush = async () => {
    setPushBusy(true);
    setPushFeedback({ text: '', isError: false });
    try {
      const res = await sendTestPushNotification();
      const ok = Number(res?.sentCount || 0) > 0;
      if (!ok) {
        setPushSubscribed(false);
        setPushDeviceCount(0);
      }
      const msg = res?.message || (ok
        ? 'Đã gửi thông báo thử nghiệm tới thiết bị của bạn.'
        : 'Tài khoản chưa đăng ký thiết bị nhận thông báo.');
      setPushFeedback({ text: msg, isError: !ok });
      showToast(msg, ok ? 'success' : 'warning');
    } catch (err) {
      const msg = toUserMessage(err?.response?.data?.message || err?.message, 'Không thể gửi thông báo thử nghiệm.');
      setPushFeedback({ text: msg, isError: true });
      showToast(msg, 'error');
    } finally {
      setPushBusy(false);
    }
  };

  const handleSaveFarmInfo = async (e) => {
    e.preventDefault();
    if (!canEditFarm || isLoadingFarm || isSavingFarm || farmError) return;
    if (![farmInfo.name, farmInfo.owner, farmInfo.phone].every(value => value?.trim())) {
      showToast('Vui lòng nhập tên cơ sở, người đại diện và số điện thoại.', 'error');
      return;
    }
    setIsSavingFarm(true);
    setSavedSuccess(false);
    try {
      const saved = await updateFarm(farmInfo);
      setFarmInfo(saved);
      saveFarmInfo(saved);
      setSavedSuccess(true);
      showToast('Đã lưu thông tin cơ sở trang trại thành công!', 'success');
    } catch (error) {
      const details = error.response?.data?.data;
      showToast(details && typeof details === 'object'
        ? Object.values(details).join('. ')
        : error.response?.data?.message || 'Không lưu được thông tin trang trại. Vui lòng thử lại.', 'error');
    } finally {
      setIsSavingFarm(false);
    }
  };

  const handleSaveNotifications = async (e) => {
    e.preventDefault();
    if (savingNotif) return;
    setSavingNotif(true);
    setNotifSaved(false);
    setNotifError('');
    try {
      const payload = {
        ...DEFAULT_NOTIFICATION_PREFS,
        ...notifSettings,
        debtReminderEnabled: isWorker ? false : Boolean(notifSettings.debtReminderEnabled),
      };
      const saved = await updateNotificationPreferences(payload, user?.email);
      setNotifSettings(saved);
      setNotifSaved(true);
      showToast('MSG20', 'success');
    } catch (err) {
      const msg = err?.response?.data?.message || 'Không thể lưu tùy chọn thông báo. Vui lòng thử lại.';
      setNotifError(msg);
      showToast(msg, 'error');
    } finally {
      setSavingNotif(false);
    }
  };

  const roleCards = [
    {
      roleCode: 'ROLE_FARM_OWNER',
      title: 'Chủ trang trại',
      icon: ShieldCheck,
      count: roleSummary?.ownerCount,
      description: 'Quản trị toàn diện trang trại, thiết lập danh mục, chương trình nuôi, nhân sự, IoT và tài chính.',
    },
    {
      roleCode: 'ROLE_ACCOUNTANT',
      title: 'Kế toán',
      icon: Calculator,
      count: roleSummary?.accountantCount,
      description: 'Quản lý hóa đơn nhập hàng OCR, đơn xuất bán, công nợ đối tác, tồn kho và báo cáo 8 tab.',
    },
    {
      roleCode: 'ROLE_FARM_WORKER',
      title: 'Công nhân',
      icon: Wrench,
      count: roleSummary?.workerCount,
      description: 'Thực hiện việc hằng ngày, ghi cám, cân mẫu và hao hụt trong các khu nuôi & chuồng được giao.',
    },
  ];

  const visibleToggles = NOTIFICATION_TOGGLES.filter((item) => !item.hideForWorker || !isWorker);

  return (
    <FarmShiftLayout
      pageTitle={isStandaloneNotificationsPage ? 'Thông báo cá nhân & Cảnh báo' : 'Thiết lập chung'}
      breadcrumbs={[{ label: isStandaloneNotificationsPage ? 'Thông báo cá nhân & Cảnh báo' : 'Thiết lập chung' }]}
    >
      {/* ── Tabs Navigation (4 General Settings Tabs) ── */}
      {!isStandaloneNotificationsPage && (
        <div className="farmshift-tabs">
          <button
            className={`farmshift-tab-btn ${activeTab === 'info' ? 'active' : ''}`}
            onClick={() => setActiveTab('info')}
          >
            Thông tin cơ sở &amp; Trang trại
          </button>
          <button
            className={`farmshift-tab-btn ${activeTab === 'barn_roles' ? 'active' : ''}`}
            onClick={() => setActiveTab('barn_roles')}
          >
            Vai trò khu nuôi
          </button>
          <button
            className={`farmshift-tab-btn ${activeTab === 'roles' ? 'active' : ''}`}
            onClick={() => setActiveTab('roles')}
          >
            Phân vai trò chung
          </button>
          <button
            className={`farmshift-tab-btn ${activeTab === 'notifications' ? 'active' : ''}`}
            onClick={() => setActiveTab('notifications')}
          >
            Thông báo cá nhân &amp; Cảnh báo
          </button>
        </div>
      )}

      {/* ── Tab 1: Thông tin cơ sở ────────────────────────── */}
      {activeTab === 'info' && (
        <div className="farmshift-card" style={{ maxWidth: '800px' }}>
          <div className="farmshift-card-header">
            <h3 className="farmshift-card-title">Cài đặt thông tin Hộ kinh doanh / Trang trại</h3>
            {savedSuccess && (
              <span className="farmshift-badge farmshift-badge-success">
                <CheckCircle size={14} aria-hidden="true" /> Đã lưu thành công!
              </span>
            )}
          </div>
          <form onSubmit={handleSaveFarmInfo} onChange={() => setSavedSuccess(false)}>
            {isLoadingFarm && <p role="status" style={{ margin: '12px 20px 0' }}>Đang tải thông tin trang trại...</p>}
            {farmError && <p role="alert" style={{ margin: '12px 20px 0', color: '#be123c' }}>{farmError}</p>}
            {!canEditFarm && (
              <p className={styles.rbacNotice}>
                <ShieldCheck size={16} aria-hidden="true" />
                Chỉ Chủ trang trại mới có quyền thay đổi thông tin pháp lý của cơ sở.
              </p>
            )}
            <fieldset disabled={isLoadingFarm || isSavingFarm || !canEditFarm || !!farmError} style={{ border: 0, padding: 0, margin: 0, minWidth: 0 }}>
              <div className="farmshift-card-body">
                <div className={styles.formGrid2}>
                  <div className="farmshift-form-group">
                    <label className="farmshift-form-label">Tên cơ sở / Hộ kinh doanh *</label>
                    <input
                      type="text"
                      required
                      className="farmshift-form-control"
                      value={farmInfo.name}
                      maxLength={200}
                      onChange={(e) => setFarmInfo({ ...farmInfo, name: e.target.value })}
                    />
                  </div>
                  <div className="farmshift-form-group">
                    <label className="farmshift-form-label">Chủ hộ / Người đại diện *</label>
                    <input
                      type="text"
                      required
                      className="farmshift-form-control"
                      value={farmInfo.owner}
                      maxLength={100}
                      onChange={(e) => setFarmInfo({ ...farmInfo, owner: e.target.value })}
                    />
                  </div>
                </div>

                <div className={styles.formGrid2}>
                  <div className="farmshift-form-group">
                    <label className="farmshift-form-label">Số điện thoại *</label>
                    <input
                      type="text"
                      required
                      className="farmshift-form-control"
                      value={farmInfo.phone}
                      maxLength={20}
                      inputMode="tel"
                      onChange={(e) => setFarmInfo({ ...farmInfo, phone: e.target.value })}
                    />
                  </div>
                  <div className="farmshift-form-group">
                    <label className="farmshift-form-label">Quy mô chăn nuôi</label>
                    <input
                      type="text"
                      className="farmshift-form-control"
                      value={farmInfo.scale}
                      maxLength={100}
                      onChange={(e) => setFarmInfo({ ...farmInfo, scale: e.target.value })}
                    />
                  </div>
                </div>

                <div className="farmshift-form-group">
                  <label className="farmshift-form-label">Địa chỉ trang trại</label>
                  <input
                    type="text"
                    className="farmshift-form-control"
                    value={farmInfo.address}
                    maxLength={500}
                    onChange={(e) => setFarmInfo({ ...farmInfo, address: e.target.value })}
                  />
                </div>

                <div className="farmshift-form-group">
                  <label className="farmshift-form-label">Mô hình sản xuất chính</label>
                  <input
                    type="text"
                    className="farmshift-form-control"
                    value={farmInfo.type}
                    maxLength={200}
                    onChange={(e) => setFarmInfo({ ...farmInfo, type: e.target.value })}
                  />
                </div>
              </div>
              <div className="farmshift-card-header" style={{ justifyContent: 'flex-end', backgroundColor: 'var(--color-surface-soft)' }}>
                <button type="submit" className="farmshift-btn farmshift-btn-mint" aria-busy={isSavingFarm}>
                  <Save size={15} /> {isSavingFarm ? 'Đang lưu...' : 'Cập nhật thông tin'}
                </button>
              </div>
            </fieldset>
          </form>
        </div>
      )}

      {/* ── Tab 2: Phân vai trò trong khu nuôi ──────────────── */}
      {activeTab === 'barn_roles' && <BarnResponsibilities canEdit={canEditFarm} />}

      {/* ── Tab 3: Phân vai trò chung ─────────────────────── */}
      {activeTab === 'roles' && (
        <div className={`farmshift-card ${styles.roleSection}`}>
          <div className={`farmshift-card-header ${styles.roleHeader}`}>
            <div className={styles.roleHeaderText}>
              <h3 className="farmshift-card-title">Phân quyền chức năng theo vị trí công việc</h3>
            </div>
            {canEditFarm && (
              <div className={styles.roleHeaderActions}>
                <button
                  type="button"
                  className="farmshift-btn farmshift-btn-mint"
                  onClick={() => navigate('/account')}
                >
                  <Users size={15} aria-hidden="true" />
                  <span>Quản lý Tài khoản &amp; Nhân sự</span>
                  <ArrowUpRight size={14} aria-hidden="true" />
                </button>
              </div>
            )}
          </div>

          <div className={styles.roleSummaryGrid}>
            {roleCards.map((card) => {
              const Icon = card.icon;
              return (
                <article key={card.roleCode} className={styles.roleCard}>
                  <div className={styles.roleCardTop}>
                    <span className={styles.roleCardTitleWrap}>
                      <span className={styles.roleIconBadge}>
                        <Icon size={16} aria-hidden="true" />
                      </span>
                      <span>{card.title}</span>
                    </span>
                    <span className={styles.roleCountPill}>
                      {typeof card.count === 'number' ? `${card.count} tài khoản` : '— tài khoản'}
                    </span>
                  </div>
                  <p className={styles.roleDesc}>{card.description}</p>
                </article>
              );
            })}
          </div>

          <RolePermissionsEditor counts={Object.fromEntries(roleCards.map(card => [card.roleCode, card.count]))} />
        </div>
      )}

      {/* ── Tab 4: Thông báo cá nhân & Cảnh báo ─────────────── */}
      {activeTab === 'notifications' && (
        <div className={`farmshift-card ${styles.notifCard}`}>
          <div className={`farmshift-card-header ${styles.notifHeader}`}>
            <div className={styles.notifHeaderText}>
              <h3 className="farmshift-card-title">Cấu hình kênh &amp; Loại thông báo hệ thống</h3>
              <p className={styles.notifSubtitle}>
                Tài khoản: <strong>{user?.name || 'Chủ trang trại'}</strong>
              </p>
            </div>
            {notifSaved && (
              <span className="farmshift-badge farmshift-badge-success">
                <CheckCircle size={14} aria-hidden="true" /> Đã lưu cài đặt thông báo!
              </span>
            )}
          </div>
          <form onSubmit={handleSaveNotifications} onChange={() => { setNotifSaved(false); setNotifError(''); }}>
            <div className={`farmshift-card-body ${styles.notifBody}`}>
              {/* Khu vực quản lý Thông báo đẩy Web Push (VAPID) cho Điện thoại & Trình duyệt */}
              <div className={styles.webPushCard}>
                <div className={styles.webPushTop}>
                  <div className={styles.webPushLead}>
                    <span className={styles.webPushIcon}>
                      <BellRing size={17} aria-hidden="true" />
                    </span>
                    <div className={styles.webPushInfo}>
                      <div className={styles.webPushHeading}>
                        <strong className={styles.webPushTitle}>
                          Thông báo đẩy về Điện thoại &amp; Trình duyệt (Web Push)
                        </strong>
                        <span className={`farmshift-badge ${pushSubscribed ? 'farmshift-badge-success' : 'farmshift-badge-neutral'}`}>
                          {pushSubscribed
                            ? (pushDeviceCount > 0 ? `Đang bật · ${pushDeviceCount} thiết bị` : 'Đang bật trên thiết bị này')
                            : (pushDeviceCount > 0 ? `Chưa bật trên máy này · ${pushDeviceCount} thiết bị khác` : 'Chưa bật trên thiết bị này')}
                        </span>
                      </div>
                      <p className={styles.webPushDesc}>
                        Nhận cảnh báo khi đóng trình duyệt.
                      </p>
                    </div>
                  </div>
                  <div className={styles.webPushActions}>
                    <button
                      type="button"
                      className={`farmshift-btn ${pushSubscribed ? 'farmshift-btn-secondary' : 'farmshift-btn-mint'}`}
                      onClick={handleToggleWebPush}
                      disabled={pushBusy || (!pushSubscribed && !pushSupported)}
                      title={pushSubscribed ? 'Bấm để tắt thông báo đẩy trên thiết bị này' : 'Bật nhận thông báo đẩy khi đóng trình duyệt'}
                    >
                      {pushSubscribed ? <BellOff size={15} /> : <BellRing size={15} />}
                      <span>{pushSubscribed ? 'Đang bật thông báo ĐT' : 'Bật thông báo ĐT'}</span>
                    </button>
                    <button
                      type="button"
                      className="farmshift-btn farmshift-btn-secondary"
                      onClick={handleSendTestPush}
                      disabled={pushBusy}
                      title="Gửi thông báo đẩy thử nghiệm tới các thiết bị đã đăng ký"
                    >
                      <Send size={14} />
                      <span>Gửi thử</span>
                    </button>
                  </div>
                </div>

                {showIosInstallHint && (
                  <p className={styles.webPushHint}>
                    iPhone/iPad: <strong>Chia sẻ &rarr; Thêm vào MH chính</strong>.
                  </p>
                )}
                {!pushSupported && !showIosInstallHint && (
                  <p className={styles.webPushHintMuted}>
                    Trình duyệt chưa hỗ trợ Web Push.
                  </p>
                )}
                {pushFeedback.text && (
                  <p
                    role={pushFeedback.isError ? 'alert' : 'status'}
                    className={pushFeedback.isError ? styles.pushFeedbackError : styles.pushFeedbackOk}
                  >
                    {pushFeedback.text}
                  </p>
                )}
              </div>

              {notifError && <p role="alert" className={styles.notifErrorAlert}>{notifError}</p>}

              <div className={styles.toggleList}>
                {visibleToggles.map((toggle, idx) => {
                  const isLast = idx === visibleToggles.length - 1;
                  const Icon = toggle.icon;
                  const checked = Boolean(notifSettings[toggle.key]);
                  const toneClass = toggle.tone === 'coral'
                    ? styles.toggleIconCoral
                    : toggle.tone === 'blue'
                      ? styles.toggleIconBlue
                      : toggle.tone === 'amber'
                        ? styles.toggleIconAmber
                        : styles.toggleIconTeal;
                  return (
                    <div
                      key={toggle.key}
                      className={`${styles.toggleRow} ${isLast ? styles.toggleRowLast : ''}`}
                    >
                      <label htmlFor={toggle.id} className={styles.toggleLabel}>
                        <span className={`${styles.toggleIcon} ${toneClass}`} aria-hidden="true">
                          <Icon size={16} />
                        </span>
                        <span className={styles.toggleText}>
                          <strong
                            className={toggle.highlight ? styles.toggleTitleHighlight : styles.toggleTitle}
                          >
                            {toggle.title}
                          </strong>
                          <span className={styles.toggleDesc}>
                            {toggle.description}
                          </span>
                        </span>
                      </label>
                      <input
                        id={toggle.id}
                        type="checkbox"
                        checked={checked}
                        disabled={savingNotif}
                        onChange={(e) => setNotifSettings((prev) => ({
                          ...prev,
                          [toggle.key]: e.target.checked,
                        }))}
                        className={styles.toggleSwitch}
                      />
                    </div>
                  );
                })}
              </div>
            </div>
            <div className={`farmshift-card-header ${styles.notifFooter}`}>
              <button type="submit" className="farmshift-btn farmshift-btn-mint" disabled={savingNotif} aria-busy={savingNotif}>
                <Save size={15} /> {savingNotif ? 'Đang lưu...' : 'Lưu thiết lập thông báo'}
              </button>
            </div>
          </form>
        </div>
      )}
    </FarmShiftLayout>
  );
};
