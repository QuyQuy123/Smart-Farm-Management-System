import React from 'react';
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { SuppliersView } from '../features/farmshift/SuppliersView';
import * as service from '../services/supplierService';
import * as debtService from '../services/debtService';
import { listProductTypes } from '../services/productTypeService';

const mocks = vi.hoisted(() => ({ role: 'ROLE_FARM_OWNER', showToast: vi.fn() }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: mocks.role } }) }));
vi.mock('../context/NotificationContext', () => ({ useNotification: () => ({ showToast: mocks.showToast }) }));
vi.mock('../services/supplierService', () => ({ listSuppliers: vi.fn(), createSupplier: vi.fn(), updateSupplier: vi.fn(), deleteSupplier: vi.fn() }));
vi.mock('../services/debtService', () => ({ getSupplierDebtHistory: vi.fn() }));
vi.mock('../services/productTypeService', () => ({ listProductTypes: vi.fn() }));
const originalShow = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal');
const originalClose = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close');
beforeAll(() => {
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value() { this.setAttribute('open', ''); } });
  Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value() { this.removeAttribute('open'); } });
});
afterAll(() => {
  if (originalShow) Object.defineProperty(HTMLDialogElement.prototype, 'showModal', originalShow); else delete HTMLDialogElement.prototype.showModal;
  if (originalClose) Object.defineProperty(HTMLDialogElement.prototype, 'close', originalClose); else delete HTMLDialogElement.prototype.close;
});
let items;
describe('Supplier CRUD', () => {
  beforeEach(() => {
    vi.resetAllMocks(); mocks.role = 'ROLE_FARM_OWNER';
    items = [{ id: 1, code: 'NCC_HIDDEN', name: 'Công ty A', representative: 'Nguyễn Văn A', phone: '0912345678', productTypeId: 10, productTypeName: 'Thuốc thú y', createdAt: '2026-10-18T12:00:01' }];
    service.listSuppliers.mockImplementation(async () => [...items]);
    listProductTypes.mockResolvedValue([{ id: 10, name: 'Thuốc thú y' }]);
    debtService.getSupplierDebtHistory.mockResolvedValue({ supplierId: 1, totalPurchased: 10000000, totalPaid: 4000000, currentDebt: 6000000, ledger: [] });
    service.createSupplier.mockImplementation(async data => { const supplier = { ...items[0], ...data, id: 2 }; items.push(supplier); return supplier; });
    service.updateSupplier.mockImplementation(async (id, data) => { items = items.map(item => item.id === id ? { ...item, ...data } : item); });
    service.deleteSupplier.mockImplementation(async id => { items = items.filter(item => item.id !== id); });
  });
  it('creates, views, edits and deletes suppliers without displaying their internal code', async () => {
    render(<SuppliersView />);
    await screen.findByText('Công ty A');
    expect(screen.queryByText('NCC_HIDDEN')).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: /Mã/ })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Thêm nhà cung cấp' }));
    let dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText(/Đơn vị cung cấp/), { target: { value: 'Công ty B' } });
    fireEvent.change(within(dialog).getByLabelText(/Người đại diện/), { target: { value: 'Nguyễn Văn B' } });
    fireEvent.change(within(dialog).getByLabelText(/Số điện thoại/), { target: { value: '0987654321' } });
    await within(dialog).findByRole('option', { name: 'Thuốc thú y' });
    fireEvent.change(within(dialog).getByRole('combobox'), { target: { value: '10' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu nhà cung cấp' }));
    await screen.findByText('Công ty B');
    expect(service.createSupplier).toHaveBeenCalledWith({ name: 'Công ty B', representative: 'Nguyễn Văn B', phone: '0987654321', productTypeId: 10 });
    expect(mocks.showToast).toHaveBeenCalledWith('Đã lưu nhà cung cấp thành công.', 'success');
    fireEvent.click(screen.getByRole('button', { name: 'Xem Công ty B' }));
    dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByLabelText('Nhóm nhà cung cấp')).toHaveValue('Thuốc thú y');
    expect(within(dialog).queryByText('NCC_HIDDEN')).not.toBeInTheDocument();
    fireEvent.click(within(dialog).getAllByRole('button', { name: 'Đóng' })[0]);
    fireEvent.click(screen.getByRole('button', { name: 'Sửa Công ty B' }));
    dialog = await screen.findByRole('dialog');
    await within(dialog).findByRole('option', { name: 'Thuốc thú y' });
    fireEvent.change(within(dialog).getByLabelText(/Đơn vị cung cấp/), { target: { value: 'Công ty C' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu nhà cung cấp' }));
    await screen.findByText('Công ty C');
    fireEvent.click(screen.getByRole('button', { name: 'Xóa Công ty C' }));
    expect(service.deleteSupplier).not.toHaveBeenCalled();
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Xóa nhà cung cấp' }));
    await waitFor(() => expect(screen.queryByText('Công ty C')).not.toBeInTheDocument());
    expect(service.deleteSupplier).toHaveBeenCalledWith(2);
  });
  it('disables saving when there are no product types to select', async () => {
    listProductTypes.mockResolvedValue([]);
    render(<SuppliersView />);
    fireEvent.click(screen.getByRole('button', { name: 'Thêm nhà cung cấp' }));
    await screen.findByText('Chưa có nhóm. Vui lòng thêm dữ liệu trong tab Loại hàng hóa trước.');
    expect(screen.getByRole('button', { name: 'Lưu nhà cung cấp' })).toBeDisabled();
  });
  it('allows workers to view but hides write actions', async () => {
    mocks.role = 'ROLE_FARM_WORKER';
    render(<SuppliersView />);
    await screen.findByText('Công ty A');
    expect(screen.queryByRole('button', { name: 'Thêm nhà cung cấp' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Sửa Công ty A' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Xem Công ty A' })).toBeInTheDocument();
  });

  it('allows accountants to create and edit suppliers while hiding delete, and renders supplier debt history in view modal (FIN-10, FIN-11, FIN-12, FIN-18)', async () => {
    mocks.role = 'ROLE_ACCOUNTANT';
    debtService.getSupplierDebtHistory.mockResolvedValueOnce({
      supplierId: 1,
      email: 'ncca@farm.vn',
      taxCode: '0300112233',
      address: 'Hà Nội',
      paymentPolicy: 'Gối đầu 30 ngày',
      totalPurchased: 25000000,
      totalPaid: 10000000,
      currentDebt: 15000000,
      ledger: [
        { entryType: 'PURCHASE_INVOICE', date: '2026-10-10', referenceCode: 'NH000101', description: 'Mua cám đợt 1', debitAmount: 25000000, creditAmount: 0, runningBalance: 25000000 },
        { entryType: 'PAYMENT', date: '2026-10-12', referenceCode: 'TT-NH000101', description: 'Trả tiền đợt 1', debitAmount: 0, creditAmount: 10000000, runningBalance: 15000000 }
      ]
    });

    render(<SuppliersView />);
    await screen.findByText('Công ty A');
    expect(screen.getByRole('button', { name: 'Thêm nhà cung cấp' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sửa Công ty A' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Xóa Công ty A' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Xem Công ty A' }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('NH000101')).toBeInTheDocument();
    expect(within(dialog).getByText('ncca@farm.vn')).toBeInTheDocument();
    expect(within(dialog).getAllByText('25.000.000 đ').length).toBeGreaterThanOrEqual(1);
    expect(within(dialog).getAllByText('10.000.000 đ').length).toBeGreaterThanOrEqual(1);
    expect(within(dialog).getAllByText('15.000.000 đ').length).toBeGreaterThanOrEqual(1);
  });

  it('blocks backdrop click and cancel when edit dialog is dirty, but allows when clean or in view mode', async () => {
    render(<SuppliersView />);
    await screen.findByText('Công ty A');

    // View mode is always dismissible on backdrop click
    fireEvent.click(screen.getByRole('button', { name: 'Xem Công ty A' }));
    const viewDialog = await screen.findByRole('dialog');
    fireEvent.click(viewDialog);
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    // Edit mode: dirty blocks backdrop click and cancel
    fireEvent.click(screen.getByRole('button', { name: 'Sửa Công ty A' }));
    const editDialog = await screen.findByRole('dialog');
    const nameInput = within(editDialog).getByLabelText(/Đơn vị cung cấp/);
    fireEvent.change(nameInput, { target: { value: 'Công ty A (đã sửa)' } });

    fireEvent.click(editDialog);
    expect(screen.getByRole('dialog')).toBeInTheDocument();

    fireEvent(editDialog, new Event('cancel', { cancelable: true }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();

    // Reverting to initial value makes it clean -> backdrop click closes it
    fireEvent.change(nameInput, { target: { value: 'Công ty A' } });
    fireEvent.click(editDialog);
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });
  it('shows seven rows per page and searches across the whole catalog', async () => {
    const template = items[0];
    items = Array.from({ length: 15 }, (_, index) => ({ ...template, id: 1000 + index,
      code: `PG${index + 1}`, name: `Pagination item ${String(index + 1).padStart(2, '0')}` }));
    render(<SuppliersView />);
    await screen.findByRole('button', { name: 'Xem Pagination item 01' });
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(7);
    expect(screen.queryByRole('button', { name: 'Xem Pagination item 08' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getByRole('button', { name: 'Xem Pagination item 08' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(7);
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(1);
    expect(screen.getByRole('button', { name: 'Sau' })).toBeDisabled();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm nhà cung cấp' }), { target: { value: 'Pagination item 01' } });
    expect(screen.getByRole('button', { name: 'Xem Pagination item 01' })).toBeInTheDocument();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm nhà cung cấp' }), { target: { value: '' } });
    expect(screen.getByRole('button', { name: 'Trước' })).toBeDisabled();
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(7);
  });

});
