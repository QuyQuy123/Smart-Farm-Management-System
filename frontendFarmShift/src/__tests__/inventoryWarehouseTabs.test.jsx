import React from 'react';
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { InventoryView } from '../features/farmshift/InventoryView';
import { listInventoryItems } from '../services/inventoryItemService';
import { listWarehouseCategories, updateWarehouseOrder, WAREHOUSE_CATEGORIES_CHANGED } from '../services/warehouseCategoryService';
import { INVENTORY_CHANGED } from '../utils/inventoryEvents';

vi.mock('../layouts/FarmShiftLayout', () => ({ FarmShiftLayout: ({ children, actions }) => <div>{actions}{children}</div> }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: 'ROLE_FARM_OWNER' } }) }));
vi.mock('../context/NotificationContext', () => ({ useNotification: () => ({ showToast: vi.fn() }) }));
vi.mock('../services/inventoryItemService', () => ({ listInventoryItems: vi.fn(), createInventoryItem: vi.fn(), updateInventoryItem: vi.fn(), deleteInventoryItem: vi.fn() }));
vi.mock('../services/warehouseCategoryService', () => ({ listWarehouseCategories: vi.fn(), updateWarehouseOrder: vi.fn(), WAREHOUSE_CATEGORIES_CHANGED: 'warehouse-categories-changed' }));
const category = { id: 5, name: 'Kho mới từ database' };
const renderView = () => render(<MemoryRouter><InventoryView /></MemoryRouter>);

const originalShowModal = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal');
const originalClose = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close');
beforeAll(() => {
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value() { this.setAttribute('open', ''); } });
  Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value() { this.removeAttribute('open'); } });
});
afterAll(() => {
  for (const [name, original] of [['showModal', originalShowModal], ['close', originalClose]]) {
    if (original) Object.defineProperty(HTMLDialogElement.prototype, name, original);
    else delete HTMLDialogElement.prototype[name];
  }
});

describe('Inventory warehouse category tabs', () => {
  it('shows kg next to packages and refreshes both after a feeding stock event', async () => {
    const item = { id: 99, warehouseId: 5, productId: 9, name: 'Cám GT2', stock: 100, price: 310000,
      unitId: 1, unitName: 'Bao', unitContentQuantity: 25, unitContentUnit: 'KG' };
    listInventoryItems.mockResolvedValue([item]);
    renderView();
    expect(await screen.findByText('2.500 kg')).toBeInTheDocument();
    expect(screen.getByText('100')).toBeInTheDocument();
    listInventoryItems.mockResolvedValue([{ ...item, stock: 97.72 }]);
    await act(async () => { window.dispatchEvent(new Event(INVENTORY_CHANGED)); });
    expect(await screen.findByText('2.443 kg')).toBeInTheDocument();
    expect(screen.getByText('97 bao')).toBeInTheDocument();
    expect(screen.getByText('1 bao lẻ 18 kg')).toBeInTheDocument();
    listInventoryItems.mockResolvedValue([{ ...item, stock: 93.1618 }]);
    await act(async () => { window.dispatchEvent(new Event(INVENTORY_CHANGED)); });
    expect(await screen.findByText('2.329 kg')).toBeInTheDocument();
    expect(screen.getByText('93 bao')).toBeInTheDocument();
    expect(screen.getByText('1 bao lẻ 4 kg')).toBeInTheDocument();
  });
  beforeEach(() => {
    vi.resetAllMocks();
    listInventoryItems.mockResolvedValue([]);
    listWarehouseCategories.mockResolvedValue([category]);
  });

  it('uses database categories instead of static tabs and refreshes after changes', async () => {
    renderView();
    const tab = await screen.findByRole('button', { name: category.name });
    expect(tab).toHaveClass('active');
    expect(screen.queryByRole('button', { name: 'Tất cả hàng hóa' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Con giống' })).not.toBeInTheDocument();
    expect(screen.getByText('Chưa có hàng hóa thuộc danh mục kho này.')).toBeInTheDocument();
    listWarehouseCategories.mockResolvedValue([category, { id: 6, name: 'Kho vừa tạo' }]);
    await act(async () => { window.dispatchEvent(new Event(WAREHOUSE_CATEGORIES_CHANGED)); });
    fireEvent.click(await screen.findByRole('button', { name: 'Kho vừa tạo' }));
    expect(screen.getByRole('button', { name: 'Kho vừa tạo' })).toHaveClass('active');
    listWarehouseCategories.mockResolvedValue([{ id: 5, name: 'Kho đã đổi tên' }]);
    await act(async () => { window.dispatchEvent(new Event(WAREHOUSE_CATEGORIES_CHANGED)); });
    expect(await screen.findByRole('button', { name: 'Kho đã đổi tên' })).toHaveClass('active');
    expect(screen.queryByRole('button', { name: 'Kho vừa tạo' })).not.toBeInTheDocument();
  });

  it('paginates each warehouse by seven products and resets on search or tab changes', async () => {
    const makeItems = (prefix, warehouseId, count) => Array.from({ length: count }, (_, index) => ({
      id: warehouseId * 100 + index, productId: warehouseId * 100 + index, warehouseId,
      name: `${prefix}-${String(index + 1).padStart(2, '0')}`, stock: 1, price: 1000, unitName: 'Bao',
    }));
    listWarehouseCategories.mockResolvedValue([category, { id: 6, name: 'Kho B' }]);
    listInventoryItems.mockImplementation(async id => id === 5 ? makeItems('A', 5, 15) : makeItems('B', 6, 8));
    renderView();
    await screen.findByRole('button', { name: 'Xem A-01' });
    expect(screen.getAllByRole('button', { name: /^Xem A-/ })).toHaveLength(7);
    expect(screen.queryByRole('button', { name: 'Xem A-08' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Trước' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getByRole('button', { name: 'Xem A-08' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Xem A-/ })).toHaveLength(7);
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getAllByRole('button', { name: /^Xem A-/ })).toHaveLength(1);
    expect(screen.getByRole('button', { name: 'Sau' })).toBeDisabled();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm hàng hóa' }), { target: { value: 'A-01' } });
    expect(screen.getByRole('button', { name: 'Xem A-01' })).toBeInTheDocument();
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm hàng hóa' }), { target: { value: '' } });
    expect(screen.getAllByRole('button', { name: /^Xem A-/ })).toHaveLength(7);
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    fireEvent.click(screen.getByRole('button', { name: 'Kho B' }));
    await screen.findByRole('button', { name: 'Xem B-01' });
    expect(screen.getAllByRole('button', { name: /^Xem B-/ })).toHaveLength(7);
    fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
    expect(screen.getByRole('button', { name: 'Xem B-08' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Xem B-/ })).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: category.name }));
    await screen.findByRole('button', { name: 'Xem A-01' });
    expect(screen.getByRole('button', { name: 'Trước' })).toBeDisabled();
  });

  it('paginates grouped mobile products and clamps the page when stock data shrinks', async () => {
    const originalWidth = window.innerWidth;
    Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 390 });
    try {
      const products = Array.from({ length: 14 }, (_, index) => ({
        id: index + 1, productId: index + 1, warehouseId: 5, name: `Mobile-${index + 1}`,
        stock: 1, price: 1000, unitName: 'Bao',
      }));
      listInventoryItems.mockResolvedValue([...products, { ...products[0], id: 99 }]);
      renderView();
      await screen.findByText('Mobile-1');
      expect(screen.getAllByTestId('responsive-mobile-card')).toHaveLength(7);
      expect(screen.queryByText('Mobile-8')).not.toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: 'Sau' }));
      expect(screen.getByText('Mobile-8')).toBeInTheDocument();
      expect(screen.getAllByTestId('responsive-mobile-card')).toHaveLength(7);
      listInventoryItems.mockResolvedValue(products.slice(0, 7));
      await act(async () => { window.dispatchEvent(new Event(INVENTORY_CHANGED)); });
      await screen.findByText('Mobile-1');
      expect(screen.getAllByTestId('responsive-mobile-card')).toHaveLength(7);
      expect(screen.queryByRole('navigation', { name: 'Phân trang hàng hóa' })).not.toBeInTheDocument();
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: originalWidth });
    }
  });

  it('keeps items and search intact when returning to the browser tab, but refreshes on real category changes', async () => {
    listInventoryItems.mockResolvedValue([{ id: 1, name: 'Cám gà', stock: 0, price: 1000 }]);
    renderView();
    await screen.findByRole('button', { name: 'Xem Cám gà' });
    const categoryCalls = listWarehouseCategories.mock.calls.length;
    const itemCalls = listInventoryItems.mock.calls.length;
    fireEvent.change(screen.getByRole('textbox', { name: 'Tìm hàng hóa' }), { target: { value: 'Cám' } });
    await act(async () => {
      window.dispatchEvent(new Event('focus'));
      document.dispatchEvent(new Event('visibilitychange'));
    });
    expect(listWarehouseCategories).toHaveBeenCalledTimes(categoryCalls);
    expect(listInventoryItems).toHaveBeenCalledTimes(itemCalls);
    expect(screen.getByRole('textbox', { name: 'Tìm hàng hóa' })).toHaveValue('Cám');
    expect(screen.getByRole('button', { name: 'Xem Cám gà' })).toBeInTheDocument();
    await act(async () => { window.dispatchEvent(new StorageEvent('storage', { key: WAREHOUSE_CATEGORIES_CHANGED, newValue: 'changed' })); });
    await waitFor(() => expect(listWarehouseCategories).toHaveBeenCalledTimes(categoryCalls + 1));
    await waitFor(() => expect(listInventoryItems.mock.calls.length).toBeGreaterThan(itemCalls));
  });

  it('disables creating inventory when no categories exist', async () => {
    listWarehouseCategories.mockResolvedValue([]);
    renderView();
    await screen.findByRole('link', { name: 'Thêm danh mục kho trong Thiết lập danh mục' });
    expect(screen.getByRole('button', { name: /Tạo hàng hóa/ })).toBeDisabled();
  });

  it('orders tabs by the full creation time including seconds even if the API returns them in reverse order', async () => {
    listWarehouseCategories.mockResolvedValue([
      { id: 1, name: 'Kho tạo sau', createdAt: '2026-10-18T09:30:25' },
      { id: 3, name: 'Kho tạo trước', createdAt: '2026-10-18T09:30:05' },
      { id: 2, name: 'Kho tạo giữa', createdAt: '2026-10-18T09:30:15' },
    ]);
    renderView();
    await screen.findByRole('button', { name: 'Kho tạo trước' });
    const tabs = screen.getAllByRole('button').filter(button => button.classList.contains('farmshift-tab-btn'));
    expect(tabs.map(tab => tab.textContent)).toEqual(['Kho tạo trước', 'Kho tạo giữa', 'Kho tạo sau']);
    expect(tabs[0]).toHaveClass('active');
  });

  it('shows API errors and lets users retry without falling back to mock tabs', async () => {
    listWarehouseCategories.mockRejectedValueOnce(new Error('Offline')).mockResolvedValue([category]);
    renderView();
    expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được danh mục kho');
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    await screen.findByRole('button', { name: category.name });
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument());
  });
  it('saves a dragged warehouse order and keeps the active warehouse and its data attached to its ID', async () => {
    const general = { id: 6, name: 'Kho tổng', generalWarehouse: true, sortOrder: 1 };
    listWarehouseCategories.mockResolvedValue([category, general]);
    updateWarehouseOrder.mockResolvedValue([{ ...general, sortOrder: 0 }, { ...category, sortOrder: 1 }]);
    renderView();
    await screen.findByRole('button', { name: category.name });
    fireEvent.click(screen.getByRole('button', { name: 'Sắp xếp kho' }));
    const dialog = await screen.findByRole('dialog', { name: 'Sắp xếp kho' });
    const rows = within(dialog).getAllByRole('listitem');
    const dataTransfer = { setData: vi.fn(), effectAllowed: '' };
    fireEvent.dragStart(rows[1], { dataTransfer });
    fireEvent.dragOver(rows[0], { dataTransfer });
    fireEvent.drop(rows[0], { dataTransfer });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu thứ tự' }));
    await waitFor(() => expect(updateWarehouseOrder).toHaveBeenCalledWith([6, 5]));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const tabs = screen.getAllByRole('button').filter(button => button.classList.contains('farmshift-tab-btn'));
    expect(tabs.map(tab => tab.textContent)).toEqual(['Kho tổng', category.name]);
    expect(screen.getByRole('button', { name: category.name })).toHaveClass('active');
    expect(listInventoryItems).toHaveBeenLastCalledWith(5, true);
  });

  it('cancels an order edit without saving and retains errors for a failed save', async () => {
    listWarehouseCategories.mockResolvedValue([category, { id: 6, name: 'Kho tổng', sortOrder: 1 }]);
    renderView();
    await screen.findByRole('button', { name: 'Sắp xếp kho' });
    fireEvent.click(screen.getByRole('button', { name: 'Sắp xếp kho' }));
    let dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Đưa Kho tổng lên trước' }));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Hủy' }));
    expect(updateWarehouseOrder).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: category.name })).toHaveClass('active');
    fireEvent.click(screen.getByRole('button', { name: 'Sắp xếp kho' }));
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Đưa Kho tổng lên trước' }));
    updateWarehouseOrder.mockRejectedValue({ response: { data: { message: 'Danh sách kho đã thay đổi.' } } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu thứ tự' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Danh sách kho đã thay đổi.');
    expect(within(dialog).getByRole('button', { name: 'Lưu thứ tự' })).toBeEnabled();
  });

});
