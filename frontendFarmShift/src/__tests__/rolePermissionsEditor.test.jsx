import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { RolePermissionsEditor } from '../features/farmshift/RolePermissionsEditor';
const mocks = vi.hoisted(() => ({ load: vi.fn(), save: vi.fn(), history: vi.fn(), refresh: vi.fn() }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: 'ROLE_FARM_OWNER' }, refreshPermissions: mocks.refresh }) }));
vi.mock('../services/rolePermissionService', () => ({ getRolePermissions: mocks.load, saveRolePermissions: mocks.save, getPermissionHistory: mocks.history }));
const catalog = [
  { key: 'view', group: 'Kho hàng hóa', label: 'Xem tồn kho', requires: [] },
  { key: 'edit', group: 'Kho hàng hóa', label: 'Sửa hàng hóa', requires: ['view'] },
  { key: 'pay', group: 'Hóa đơn nhập hàng', label: 'Thanh toán hóa đơn', requires: [] },
];
const accountant = { role: 'ROLE_ACCOUNTANT', version: 3, permissions: { view: true, edit: false, pay: true }, defaults: { view: true, edit: false, pay: true } };
const worker = { role: 'ROLE_FARM_WORKER', version: -1, permissions: { view: true, edit: false, pay: false }, defaults: { view: true, edit: false, pay: false } };
beforeEach(() => { vi.clearAllMocks(); mocks.load.mockResolvedValue({ catalog, roles: [accountant, worker] }); mocks.history.mockResolvedValue([]); mocks.refresh.mockResolvedValue(); mocks.save.mockImplementation(async (role, payload) => ({ ...accountant, role, ...payload, version: payload.version + 1 })); });
async function setup() {
  render(<RolePermissionsEditor counts={{ ROLE_ACCOUNTANT: 2, ROLE_FARM_WORKER: 5 }} />);
  await screen.findByText('Kho hàng hóa');
  document.querySelectorAll('details').forEach(group => {
    expect(group.open).toBe(false);
    fireEvent.click(group.querySelector('summary'));
  });
  await screen.findByRole('checkbox', { name: 'Xem tồn kho' });
}
describe('role permission editor', () => {
  it('loads persisted role policy and offers only accountant and worker editing', async () => {
    await setup();
    expect(screen.getByRole('button', { name: /Kế toán 2 tài khoản/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('checkbox', { name: 'Thanh toán hóa đơn' })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: /Công nhân 5 tài khoản/ }));
    expect(screen.getByRole('checkbox', { name: 'Thanh toán hóa đơn' })).not.toBeChecked();
    expect(screen.queryByRole('button', { name: /^Chủ trang trại/ })).not.toBeInTheDocument();
  });
  it('enables required read access and disables dependent writes together', async () => {
    await setup();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Xem tồn kho' }));
    fireEvent.click(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' }));
    expect(screen.getByRole('checkbox', { name: 'Xem tồn kho' })).toBeChecked();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Xem tồn kho' }));
    expect(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' })).not.toBeChecked();
  });
  it('saves the selected role and revision and refreshes permissions only after success', async () => {
    await setup(); fireEvent.click(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' }));
    expect(screen.getByRole('button', { name: /Công nhân 5 tài khoản/ })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
    await waitFor(() => expect(mocks.save).toHaveBeenCalledWith('ROLE_ACCOUNTANT', { version: 3, permissions: { view: true, edit: true, pay: true } }));
    await waitFor(() => expect(mocks.refresh).toHaveBeenCalledTimes(1));
    expect(screen.getByRole('button', { name: 'Lưu phân quyền' })).toBeDisabled();
  });
  it('restores defaults as a draft and cancellation does not send a request', async () => {
    await setup(); fireEvent.click(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' }));
    fireEvent.click(screen.getByRole('button', { name: 'Hủy thay đổi' }));
    expect(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' })).not.toBeChecked();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Thanh toán hóa đơn' }));
    fireEvent.click(screen.getByRole('button', { name: 'Khôi phục mặc định' }));
    fireEvent.click(screen.getByRole('button', { name: 'Khôi phục' }));
    expect(screen.getByRole('checkbox', { name: 'Thanh toán hóa đơn' })).toBeChecked();
    expect(mocks.save).not.toHaveBeenCalled();
  });
  it('keeps selections on save conflict and allows reloading latest policy', async () => {
    mocks.save.mockRejectedValue({ response: { status: 409 } }); await setup();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' }));
    fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Có người vừa thay đổi cấu hình');
    expect(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' })).toBeChecked();
    expect(mocks.refresh).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Tải lại cấu hình' }));
    await waitFor(() => expect(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' })).not.toBeChecked());
  });
  it('filters permissions without losing changes and displays audit history', async () => {
    await setup(); fireEvent.click(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' }));
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm quyền' }), { target: { value: 'Thanh toán' } });
    expect(screen.queryByRole('checkbox', { name: 'Sửa hàng hóa' })).not.toBeInTheDocument();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm quyền' }), { target: { value: '' } });
    fireEvent.click(screen.getByText('Kho hàng hóa').closest('summary'));
    expect(screen.getByRole('checkbox', { name: 'Sửa hàng hóa' })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Lịch sử thay đổi' }));
    expect(await screen.findByText('Chưa có thay đổi phân quyền.')).toBeInTheDocument();
  });
});
