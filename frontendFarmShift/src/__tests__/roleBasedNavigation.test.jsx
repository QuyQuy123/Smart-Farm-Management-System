import { beforeEach, describe, it, expect, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { permissionForPath } from '../utils/permissionRoutes';
import { FarmShiftLayout } from '../layouts/FarmShiftLayout';

const mocks = vi.hoisted(() => ({
  user: { email: 'test@farm.local', role: 'ROLE_FARM_OWNER' },
  unreadCount: 0,
  permissions: null,
}));

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: mocks.user,
    permissions: mocks.permissions,
    logout: vi.fn(),
  }),
}));

vi.mock('../context/NotificationContext', () => ({
  useNotification: () => ({
    alerts: [],
    unreadCount: mocks.unreadCount,
    markAsRead: vi.fn(),
    markAllAsRead: vi.fn(),
    clearAllAlerts: vi.fn(),
    activeToast: null,
    setActiveToast: vi.fn(),
  }),
  formatNotificationTime: () => 'Vừa xong',
  renderNotificationContent: () => '',
}));

vi.mock('../services/farmService', () => ({
  getFarm: vi.fn().mockResolvedValue({ id: 1, name: 'Trang trại Miền Bình' }),
}));

beforeEach(() => { mocks.permissions = null; });

describe('Role-Based Navigation Filtering in FarmShiftLayout', () => {
  it('renders all tabs and settings for ROLE_FARM_OWNER', () => {
    mocks.user = { email: 'owner@farm.local', role: 'ROLE_FARM_OWNER' };
    render(
      <MemoryRouter>
        <FarmShiftLayout pageTitle="Bảng tin">
          <div>Content</div>
        </FarmShiftLayout>
      </MemoryRouter>
    );

    // Nav items
    expect(screen.getByRole('link', { name: /Bảng tin/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Khu nuôi/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Việc hôm nay/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Ghi nhật ký/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Kho hàng hóa/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Hóa đơn nhập hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Quản lý bán hàng/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Sổ quỹ/i })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Tài khoản & Nhân sự/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Báo cáo & Thống kê/i })).toBeInTheDocument();

    // Settings items
    expect(screen.getByRole('link', { name: /Thiết lập danh mục/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Thiết lập chăn nuôi/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Thiết lập chung/i })).toBeInTheDocument();
  });

  it('renders only accounting tabs and hides farm/worker/settings tabs for ROLE_ACCOUNTANT', () => {
    mocks.user = { email: 'accountant@farm.local', role: 'ROLE_ACCOUNTANT' };
    render(
      <MemoryRouter>
        <FarmShiftLayout pageTitle="Bảng tin">
          <div>Content</div>
        </FarmShiftLayout>
      </MemoryRouter>
    );

    // Accountant should see:
    expect(screen.getByRole('link', { name: /Bảng tin/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Kho hàng hóa/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Xuất nhập nội bộ/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Hóa đơn nhập hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Quản lý bán hàng/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Lịch sử lứa nuôi/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Sổ quỹ/i })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Báo cáo & Thống kê/i })).toBeInTheDocument();

    // Accountant should NOT see worker/farm tabs or settings:
    expect(screen.queryByRole('link', { name: /Khu nuôi/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Việc hôm nay/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Ghi nhật ký/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Tài khoản & Nhân sự/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Thiết lập danh mục/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Thiết lập chăn nuôi/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Thiết lập chung/i })).not.toBeInTheDocument();

    expect(screen.queryByRole('button', { name: 'Tìm nhanh chức năng' })).not.toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    expect(screen.queryByText('Lịch sử lứa nuôi toàn trại')).not.toBeInTheDocument();
  });

  it('renders only worker tabs and hides financial/accounting/settings tabs for ROLE_FARM_WORKER', () => {
    mocks.user = { email: 'worker@farm.local', role: 'ROLE_FARM_WORKER' };
    render(
      <MemoryRouter>
        <FarmShiftLayout pageTitle="Việc hôm nay">
          <div>Content</div>
        </FarmShiftLayout>
      </MemoryRouter>
    );

    // Worker should see:
    expect(screen.getByRole('link', { name: /Khu nuôi/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Việc hôm nay/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Ghi nhật ký/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Kho hàng hóa/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Xuất nhập nội bộ/i })).toBeInTheDocument();

    // Worker should NOT see financial/accounting/management tabs:
    expect(screen.queryByRole('link', { name: /Bảng tin/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Hóa đơn nhập hàng/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Quản lý bán hàng/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Sổ quỹ/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Tài khoản & Nhân sự/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Báo cáo & Thống kê/i })).not.toBeInTheDocument();

    // Worker should NOT see settings:
    expect(screen.queryByRole('link', { name: /Thiết lập danh mục/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Thiết lập chăn nuôi/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Thiết lập chung/i })).not.toBeInTheDocument();
  });
  it.each(['ROLE_ACCOUNTANT', 'ROLE_FARM_WORKER'])('uses the two read checkboxes for menus and direct paths for %s', role => {
    mocks.user = { email: 'staff@farm.local', role };
    mocks.permissions = { 'dashboard.view': true, 'farm.view': true, 'farm.access': false };
    const view = render(<MemoryRouter><FarmShiftLayout pageTitle="Quyền"><div>Content</div></FarmShiftLayout></MemoryRouter>);
    expect(screen.getByRole('link', { name: /Bảng tin/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Khu nuôi/i })).toBeInTheDocument();
    for (const path of ['/areas', '/areas/1', '/barns', '/barns/1', '/cycles/history', '/cycles', '/batches']) expect(permissionForPath(path)).toBe('farm.view');
    expect(permissionForPath('/dashboard')).toBe('dashboard.view');
    mocks.permissions = { 'dashboard.view': false, 'farm.view': false, 'farm.access': true };
    view.rerender(<MemoryRouter><FarmShiftLayout pageTitle="Quyền"><div>Content</div></FarmShiftLayout></MemoryRouter>);
    expect(screen.queryByRole('link', { name: /Bảng tin/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Khu nuôi/i })).not.toBeInTheDocument();
  });
  it.each(['ROLE_ACCOUNTANT', 'ROLE_FARM_WORKER'])('uses the IoT view checkbox for navigation for %s', role => {
    mocks.user = { email: 'staff@farm.local', role };
    mocks.permissions = { 'iot.view': true, 'iot.access': false };
    const view = render(<MemoryRouter><FarmShiftLayout pageTitle="Thiết bị"><div>Content</div></FarmShiftLayout></MemoryRouter>);
    expect(screen.getByRole('link', { name: /Thiết bị IoT/i })).toBeInTheDocument();
    expect(permissionForPath('/iot')).toBe('iot.view');
    expect(permissionForPath('/view/iot')).toBe('iot.view');
    mocks.permissions = { 'iot.view': false, 'iot.access': true };
    view.rerender(<MemoryRouter><FarmShiftLayout pageTitle="Thiết bị"><div>Content</div></FarmShiftLayout></MemoryRouter>);
    expect(screen.queryByRole('link', { name: /Thiết bị IoT/i })).not.toBeInTheDocument();
  });
  it('uses saved permissions to grant and revoke menus without changing the role', () => {
    mocks.user = { email: 'accountant@farm.local', role: 'ROLE_ACCOUNTANT' };
    mocks.permissions = { 'inventory.view': true, 'iot.view': true, 'iot.access': false, 'purchase.view': false, 'reports.view': false };
    render(<MemoryRouter><FarmShiftLayout pageTitle="Quyền mới"><div>Content</div></FarmShiftLayout></MemoryRouter>);
    expect(screen.getByRole('link', { name: /Thiết bị IoT/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Kho hàng hóa/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Hóa đơn nhập hàng/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Báo cáo & Thống kê/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Thiết lập chung/i })).not.toBeInTheDocument();
  });

});

