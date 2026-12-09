import React from 'react';
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { WarehouseCategoriesView } from '../features/farmshift/WarehouseCategoriesView';
import * as service from '../services/warehouseCategoryService';

const mocks = vi.hoisted(() => ({ role: 'ROLE_FARM_OWNER', showToast: vi.fn() }));
vi.mock('../context/NotificationContext', () => ({ useNotification: () => ({ showToast: mocks.showToast }) }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: mocks.role } }) }));
vi.mock('../services/warehouseCategoryService', () => ({ listWarehouseCategories: vi.fn(), createWarehouseCategory: vi.fn(), updateWarehouseCategory: vi.fn(), deleteWarehouseCategory: vi.fn() }));
let items;
const originalShow = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal');
const originalClose = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close');

beforeAll(() => {
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value() { this.setAttribute('open', ''); } });
  Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value() { this.removeAttribute('open'); } });
});
afterAll(() => {
  if (originalShow) Object.defineProperty(HTMLDialogElement.prototype, 'showModal', originalShow);
  else delete HTMLDialogElement.prototype.showModal;
  if (originalClose) Object.defineProperty(HTMLDialogElement.prototype, 'close', originalClose);
  else delete HTMLDialogElement.prototype.close;
});

describe('Warehouse category CRUD', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mocks.role = 'ROLE_FARM_OWNER';
    items = [{ id: 1, code: 'DM000001', name: 'Kho cám', description: 'Thức ăn', itemCount: 0, createdAt: '2026-10-18T10:00:00' }];
    service.listWarehouseCategories.mockImplementation(async () => [...items]);
    service.createWarehouseCategory.mockImplementation(async data => { const item = { ...items[0], ...data, id: 2, code: 'DM000002' }; items.push(item); return item; });
    service.updateWarehouseCategory.mockImplementation(async (id, data) => { items = items.map(item => item.id === id ? { ...item, ...data } : item); return items.find(item => item.id === id); });
    service.deleteWarehouseCategory.mockImplementation(async id => { items = items.filter(item => item.id !== id); });
  });

  it('creates, reads, edits, searches and deletes a category through the API', async () => {
    render(<WarehouseCategoriesView />);
    await screen.findByText('Kho cám', { selector: 'strong' });
    fireEvent.click(screen.getByRole('button', { name: 'Thêm danh mục kho' }));
    let dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText(/Tên danh mục/), { target: { value: 'Kho thuốc' } });
    fireEvent.change(within(dialog).getByLabelText('Mô tả'), { target: { value: 'Thuốc thú y' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu danh mục' }));
    await screen.findByText('Kho thuốc', { selector: 'strong' });
    expect(service.createWarehouseCategory).toHaveBeenCalledWith({ name: 'Kho thuốc', description: 'Thuốc thú y' });
    expect(mocks.showToast).toHaveBeenCalledWith('Đã lưu danh mục kho thành công.', 'success');
    expect(screen.queryByText('Đã lưu danh mục kho thành công.')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Xem Kho thuốc' }));
    dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByLabelText(/Tên danh mục/)).toHaveAttribute('readonly');
    fireEvent.click(within(dialog).getAllByRole('button', { name: 'Đóng' })[0]);

    fireEvent.click(screen.getByRole('button', { name: 'Sửa Kho thuốc' }));
    dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText(/Tên danh mục/), { target: { value: 'Kho vắc xin' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu danh mục' }));
    await screen.findByText('Kho vắc xin');
    expect(service.updateWarehouseCategory).toHaveBeenCalledWith(2, { name: 'Kho vắc xin', description: 'Thuốc thú y' });
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm danh mục kho' }), { target: { value: 'vắc xin' } });
    expect(screen.queryByText('Kho cám', { selector: 'strong' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Xóa Kho vắc xin' }));
    expect(service.deleteWarehouseCategory).not.toHaveBeenCalled();
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Xóa danh mục' }));
    await waitFor(() => expect(service.deleteWarehouseCategory).toHaveBeenCalledWith(2));
    await screen.findByText('Không tìm thấy danh mục phù hợp.');
  });

  it('keeps the form open and shows server errors without claiming success', async () => {
    service.createWarehouseCategory.mockRejectedValue({ response: { data: { message: 'Tên danh mục kho đã tồn tại.' } } });
    render(<WarehouseCategoriesView />);
    await screen.findByText('Kho cám', { selector: 'strong' });
    fireEvent.click(screen.getByRole('button', { name: 'Thêm danh mục kho' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByLabelText(/Tên danh mục/), { target: { value: 'Kho cám' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu danh mục' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Tên danh mục kho đã tồn tại.');
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });

  it('lets workers view categories while hiding mutations', async () => {
    mocks.role = 'ROLE_FARM_WORKER';
    render(<WarehouseCategoriesView />);
    await screen.findByText('Kho cám', { selector: 'strong' });
    expect(screen.queryByRole('button', { name: 'Thêm danh mục kho' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Sửa Kho cám' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Xem Kho cám' })).toBeInTheDocument();
  });
  it('marks a warehouse as the general default from its edit form', async () => {
    render(<WarehouseCategoriesView />);
    fireEvent.click(await screen.findByRole('button', { name: 'Sửa Kho cám' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('checkbox', { name: 'Đặt làm Kho tổng' }));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu danh mục' }));
    await waitFor(() => expect(service.updateWarehouseCategory).toHaveBeenCalledWith(1, expect.objectContaining({ generalWarehouse: true })));
    expect(await screen.findByText('Kho tổng', { selector: 'span' })).toBeInTheDocument();
  });

  it('warns before deleting a stocked warehouse and locks submission while goods move to the general warehouse', async () => {
    items.push({ id: 8, name: 'Kho trung tâm', generalWarehouse: true, itemCount: 5 });
    items[0].itemCount = 3;
    let finish;
    service.deleteWarehouseCategory.mockImplementation(() => new Promise(resolve => { finish = resolve; }));
    render(<WarehouseCategoriesView />);
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa Kho cám' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByRole('note')).toHaveTextContent('Toàn bộ hàng hóa còn trong kho sẽ được chuyển về Kho trung tâm (Kho tổng)');
    expect(service.deleteWarehouseCategory).not.toHaveBeenCalled();
    const confirm = within(dialog).getByRole('button', { name: 'Xóa danh mục' });
    fireEvent.click(confirm); fireEvent.click(confirm);
    expect(confirm).toBeDisabled();
    expect(service.deleteWarehouseCategory).toHaveBeenCalledExactlyOnceWith(1);
    finish({ data: { data: { targetWarehouseName: 'Kho trung tâm' } } });
    await waitFor(() => expect(mocks.showToast).toHaveBeenCalledWith('Đã xóa kho và chuyển toàn bộ hàng hóa về Kho trung tâm.', 'success'));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('requires a replacement when deleting the current general warehouse', async () => {
    items[0].generalWarehouse = true;
    items.push({ id: 8, name: 'Kho nhận thay thế', itemCount: 0 });
    render(<WarehouseCategoriesView />);
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa Kho cám' }));
    const dialog = await screen.findByRole('dialog');
    const confirm = within(dialog).getByRole('button', { name: 'Xóa danh mục' });
    expect(confirm).toBeDisabled();
    fireEvent.change(within(dialog).getByRole('combobox', { name: /Kho tổng thay thế/ }), { target: { value: '8' } });
    expect(within(dialog).getByRole('note')).toHaveTextContent('Kho nhận thay thế (Kho tổng)');
    fireEvent.click(confirm);
    await waitFor(() => expect(service.deleteWarehouseCategory).toHaveBeenCalledWith(1, 8));
  });

  it('explains how to delete the last general warehouse without losing its goods', async () => {
    items[0].generalWarehouse = true;
    render(<WarehouseCategoriesView />);
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa Kho cám' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/Đây là kho duy nhất/)).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Xóa danh mục' })).toBeDisabled();
    expect(service.deleteWarehouseCategory).not.toHaveBeenCalled();
  });

  it('shows seven rows per page and searches across the whole catalog', async () => {
    const template = items[0];
    items = Array.from({ length: 15 }, (_, index) => ({ ...template, id: 1000 + index,
      code: `PG${index + 1}`, name: `Pagination item ${String(index + 1).padStart(2, '0')}` }));
    render(<WarehouseCategoriesView />);
    await screen.findByRole('button', { name: 'Xem Pagination item 01' });
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(7);
    expect(screen.queryByRole('button', { name: 'Xem Pagination item 08' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getByRole('button', { name: 'Xem Pagination item 08' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(7);
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(1);
    expect(screen.getByRole('button', { name: 'Sau' })).toBeDisabled();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm danh mục kho' }), { target: { value: 'Pagination item 01' } });
    expect(screen.getByRole('button', { name: 'Xem Pagination item 01' })).toBeInTheDocument();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm danh mục kho' }), { target: { value: '' } });
    expect(screen.getByRole('button', { name: 'Trước' })).toBeDisabled();
    expect(screen.getAllByRole('button', { name: /^Xem Pagination item/ })).toHaveLength(7);
  });

});
