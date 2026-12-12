import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { RolePermissionsEditor } from '../features/farmshift/RolePermissionsEditor';
const mocks = vi.hoisted(() => ({ load: vi.fn(), save: vi.fn(), history: vi.fn(), refresh: vi.fn() }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: 'ROLE_FARM_OWNER' }, refreshPermissions: mocks.refresh }) }));
vi.mock('../services/rolePermissionService', () => ({ getRolePermissions: mocks.load, saveRolePermissions: mocks.save, getPermissionHistory: mocks.history }));
const catalog = [
  { key: 'inventory.view', group: 'Kho hàng hóa & Xuất nhập nội bộ', label: 'Xem số lượng tồn kho', requires: [] },
  { key: 'inventory.manage', group: 'Kho hàng hóa & Xuất nhập nội bộ', label: 'Thêm, sửa, xóa hàng hóa', requires: ['inventory.view'] },
  { key: 'ai.use', group: 'Trợ lý AI, Giọng nói & OCR', label: 'Sử dụng Trợ lý AI', requires: [] },
  { key: 'reports.view', group: 'Báo cáo & Phân tích', label: 'Xem báo cáo', requires: [] },
];
const accountant = { role: 'ROLE_ACCOUNTANT', version: 3, permissions: { 'inventory.view': true, 'inventory.manage': false, 'reports.view': true, 'ai.use': true }, defaults: { 'inventory.view': true, 'inventory.manage': false, 'reports.view': true, 'ai.use': true } };
const worker = { role: 'ROLE_FARM_WORKER', version: -1, permissions: { 'inventory.view': true, 'inventory.manage': false, 'reports.view': false, 'ai.use': false }, defaults: { 'inventory.view': true, 'inventory.manage': false, 'reports.view': false, 'ai.use': false } };
beforeEach(() => { vi.clearAllMocks(); mocks.load.mockResolvedValue({ catalog, roles: [accountant, worker] }); mocks.history.mockResolvedValue([]); mocks.refresh.mockResolvedValue(); mocks.save.mockImplementation(async (role, payload) => ({ ...accountant, role, ...payload, version: payload.version + 1 })); });
async function setup() {
  render(<RolePermissionsEditor counts={{ ROLE_ACCOUNTANT: 2, ROLE_FARM_WORKER: 5 }} />);
  await screen.findByText('Kho hàng hóa & Xuất nhập nội bộ');
  document.querySelectorAll('details').forEach(group => {
    expect(group.open).toBe(false);
    fireEvent.click(group.querySelector('summary'));
  });
  await screen.findByRole('checkbox', { name: 'Xem số lượng tồn kho' });
}
describe('role permission editor', () => {
  it('combines purchase and sales checkboxes while preserving hidden permissions on save', async () => {
    const keys = ['purchase.view', 'sales.view', 'purchase.create', 'purchase.edit', 'sales.create', 'sales.edit', 'purchase.pay'];
    const invoiceCatalog = keys.map(key => ({ key, group: 'Invoices', label: key, requires: key.endsWith('.create') || key.endsWith('.edit') ? [key.split('.')[0] + '.view'] : [] }));
    const permissions = Object.fromEntries(keys.map(key => [key, key === 'purchase.pay']));
    mocks.load.mockResolvedValue({ catalog: invoiceCatalog, roles: [{ ...accountant, permissions }, worker] });
    render(<RolePermissionsEditor />);
    const group = await screen.findByText('Hóa đơn mua hàng & Bán hàng');
    fireEvent.click(group.closest('summary'));
    expect(screen.getAllByRole('checkbox')).toHaveLength(2);
    fireEvent.click(screen.getByRole('checkbox', { name: 'Tạo và chỉnh sửa hóa đơn (mua hàng và bán hàng)' }));
    expect(screen.getByRole('checkbox', { name: 'Xem hóa đơn (mua hàng và bán hàng)' })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
    await waitFor(() => expect(mocks.save).toHaveBeenCalledWith('ROLE_ACCOUNTANT', { version: 3, permissions: Object.fromEntries(keys.map(key => [key, true])) }));
  });
  it('loads persisted role policy and offers only accountant and worker editing', async () => {
    await setup();
    expect(screen.getByRole('button', { name: /Kế toán 2 tài khoản/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('checkbox', { name: 'Xem báo cáo' })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: /Công nhân 5 tài khoản/ }));
    expect(screen.getByRole('checkbox', { name: 'Xem báo cáo' })).not.toBeChecked();
    expect(screen.queryByRole('button', { name: /^Chủ trang trại/ })).not.toBeInTheDocument();
    expect(screen.queryByText('Trợ lý AI, Giọng nói & OCR')).not.toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: 'Sử dụng Trợ lý AI' })).not.toBeInTheDocument();
  });
  it('enables required read access and disables dependent writes together', async () => {
    await setup();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Xem số lượng tồn kho' }));
    fireEvent.click(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' }));
    expect(screen.getByRole('checkbox', { name: 'Xem số lượng tồn kho' })).toBeChecked();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Xem số lượng tồn kho' }));
    expect(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' })).not.toBeChecked();
  });
  it('saves the selected role and revision and refreshes permissions only after success', async () => {
    await setup(); fireEvent.click(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' }));
    expect(screen.getByRole('button', { name: /Công nhân 5 tài khoản/ })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
    await waitFor(() => expect(mocks.save).toHaveBeenCalledWith('ROLE_ACCOUNTANT', { version: 3, permissions: { 'inventory.view': true, 'inventory.manage': true, 'reports.view': true, 'ai.use': true } }));
    await waitFor(() => expect(mocks.refresh).toHaveBeenCalledTimes(1));
    expect(screen.getByRole('button', { name: 'Lưu phân quyền' })).toBeDisabled();
  });
  it('restores defaults as a draft and cancellation does not send a request', async () => {
    await setup(); fireEvent.click(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' }));
    fireEvent.click(screen.getByRole('button', { name: 'Hủy thay đổi' }));
    expect(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' })).not.toBeChecked();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Xem báo cáo' }));
    fireEvent.click(screen.getByRole('button', { name: 'Khôi phục mặc định' }));
    fireEvent.click(screen.getByRole('button', { name: 'Khôi phục' }));
    expect(screen.getByRole('checkbox', { name: 'Xem báo cáo' })).toBeChecked();
    expect(mocks.save).not.toHaveBeenCalled();
  });
  it('keeps selections on save conflict and allows reloading latest policy', async () => {
    mocks.save.mockRejectedValue({ response: { status: 409 } }); await setup();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' }));
    fireEvent.click(screen.getByRole('button', { name: 'Lưu phân quyền' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Có người vừa thay đổi cấu hình');
    expect(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' })).toBeChecked();
    expect(mocks.refresh).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Tải lại cấu hình' }));
    await waitFor(() => expect(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' })).not.toBeChecked());
  });
  it('filters permissions without losing changes and displays audit history', async () => {
    await setup(); fireEvent.click(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' }));
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm quyền' }), { target: { value: 'báo cáo' } });
    expect(screen.queryByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' })).not.toBeInTheDocument();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm quyền' }), { target: { value: '' } });
    fireEvent.click(screen.getByText('Kho hàng hóa & Xuất nhập nội bộ').closest('summary'));
    expect(screen.getByRole('checkbox', { name: 'Thêm, sửa, xóa hàng hóa' })).toBeChecked();
    fireEvent.click(screen.getByRole('button', { name: 'Lịch sử thay đổi' }));
    expect(await screen.findByText('Chưa có thay đổi phân quyền.')).toBeInTheDocument();
  });
});
