import React from 'react';
import { beforeAll, afterAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, within, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { InventoryView } from '../features/farmshift/InventoryView';
import * as service from '../services/inventoryItemService';
import { listBrands } from '../services/brandService';
import { fileService } from '../services/fileService';

const mocks = vi.hoisted(() => ({ role: 'ROLE_FARM_OWNER', showToast: vi.fn() }));
vi.mock('../layouts/FarmShiftLayout', () => ({ FarmShiftLayout: ({ children, actions }) => <div>{actions}{children}</div> }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { role: mocks.role } }) }));
vi.mock('../context/NotificationContext', () => ({ useNotification: () => ({ showToast: mocks.showToast }) }));
vi.mock('../services/warehouseCategoryService', () => ({ WAREHOUSE_CATEGORIES_CHANGED: 'warehouse-categories-changed', listWarehouseCategories: async () => [{ id: 1, name: 'Kho cám', createdAt: '2026-10-18T12:00:00' }] }));
vi.mock('../services/productCategoryService', () => ({ listProductCategories: async () => [{ id: 11, name: 'Cám gà', warehouseId: 1 }, { id: 12, name: 'Thuốc kho khác', warehouseId: 2 }] }));
vi.mock('../services/measurementUnitService', () => ({ listMeasurementUnits: async () => [{ id: 7, name: 'Kg', code: 'KG' }] }));
vi.mock('../services/brandService', () => ({ listBrands: vi.fn(async () => [{ id: 9, name: 'Nhãn hiệu A' }]) }));
vi.mock('../services/inventoryItemService', () => ({ listInventoryItems: vi.fn(), createInventoryItem: vi.fn(), updateInventoryItem: vi.fn(), deleteInventoryItem: vi.fn() }));
vi.mock('../services/fileService', () => ({ fileService: { uploadFile: vi.fn() } }));
const originals = {
  showModal: Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal'),
  close: Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close'),
  createObjectURL: Object.getOwnPropertyDescriptor(URL, 'createObjectURL'),
  revokeObjectURL: Object.getOwnPropertyDescriptor(URL, 'revokeObjectURL'),
};
beforeAll(() => {
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value() { this.setAttribute('open', ''); } });
  Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value() { this.removeAttribute('open'); } });
  Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: () => 'blob:preview' });
  Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: () => {} });
});
afterAll(() => {
  for (const [key, descriptor] of Object.entries(originals)) {
    const target = key.includes('ObjectURL') ? URL : HTMLDialogElement.prototype;
    if (descriptor) Object.defineProperty(target, key, descriptor); else delete target[key];
  }
});
let items;
const renderView = () => render(<MemoryRouter><InventoryView /></MemoryRouter>);
async function openCreate() {
  renderView();
  const create = screen.getByRole('button', { name: 'Tạo hàng hóa' });
  await waitFor(() => expect(create).toBeEnabled());
  fireEvent.click(create);
  const dialog = await screen.findByRole('dialog');
  await within(dialog).findByRole('option', { name: 'Kg (KG)' });
  return dialog;
}
describe('Persistent inventory CRUD', () => {
  beforeEach(() => {
    vi.resetAllMocks(); mocks.role = 'ROLE_FARM_OWNER'; items = [];
    service.listInventoryItems.mockImplementation(async () => [...items]);
    service.createInventoryItem.mockImplementation(async data => { items.push({ ...data, id: 1, name: 'Cám gà', stock: 0, unitName: 'Kg', unitCode: 'KG', brandName: 'Nhãn hiệu A', code: 'SP_HIDDEN' }); });
    service.updateInventoryItem.mockImplementation(async (id, data) => { items = items.map(item => item.id === id ? { ...item, ...data } : item); });
    service.deleteInventoryItem.mockImplementation(async id => { items = items.filter(item => item.id !== id); });
    fileService.uploadFile.mockResolvedValue('/img/products/upload.png');
  });
  it('deduplicates brand names regardless of case or surrounding spaces', async () => {
    listBrands.mockResolvedValueOnce([
      { id: 9, name: 'Dapaco' }, { id: 10, name: ' dapaco ' }, { id: 11, name: 'Nhãn hiệu B' }
    ]);
    const dialog = await openCreate();
    const select = within(dialog).getByLabelText('Nhãn hiệu');
    expect(within(select).getAllByRole('option').map(option => option.textContent)).toEqual([
      'Chọn nhãn hiệu (không bắt buộc)', 'Dapaco', 'Nhãn hiệu B'
    ]);
  });
  it('keeps the selected brand ID when editing a duplicate brand name', async () => {
    listBrands.mockResolvedValueOnce([{ id: 9, name: 'Dapaco' }, { id: 10, name: 'Dapaco' }]);
    items = [{ id: 21, name: 'Cám gà', warehouseId: 1, brandId: 10, brandName: 'Dapaco', unitId: 7, unitName: 'Kg', price: 1000, stock: 0 }];
    renderView();
    fireEvent.click(await screen.findByRole('button', { name: 'Sửa Cám gà' }));
    const dialog = await screen.findByRole('dialog');
    await within(dialog).findByRole('option', { name: 'Kg (KG)' });
    const select = within(dialog).getByLabelText('Nhãn hiệu');
    expect(within(select).getAllByRole('option', { name: 'Dapaco' })).toHaveLength(1);
    expect(select).toHaveValue('10');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu hàng hóa' }));
    await waitFor(() => expect(service.updateInventoryItem).toHaveBeenCalledWith(21, expect.objectContaining({ brandId: 10 })));
  });
  it('formats thousands while typing and sends the numeric price without grouping dots', async () => {
    const dialog = await openCreate();
    const input = within(dialog).getByLabelText(/Giá tiền/);
    fireEvent.change(input, { target: { value: '320000' } });
    expect(input).toHaveValue('320.000');
    fireEvent.change(input, { target: { value: '320.000,50' } });
    expect(input).toHaveValue('320.000,50');
    fireEvent.change(within(dialog).getByLabelText(/Tên hàng hóa/), { target: { value: 'Cám gà' } });
    fireEvent.change(within(dialog).getByLabelText(/Đơn vị/), { target: { value: '7' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu hàng hóa' }));
    await waitFor(() => expect(service.createInventoryItem).toHaveBeenCalledWith(expect.objectContaining({ price: '320000.50' })));
  });
  it('uploads an image, creates with no stock input in payload, views, edits and deletes', async () => {
    let dialog = await openCreate();
    expect(within(dialog).queryByRole('option', { name: 'Thuốc kho khác' })).not.toBeInTheDocument();
    expect(within(dialog).getByLabelText('Tồn kho')).toHaveValue('0');
    expect(within(dialog).getByLabelText('Tồn kho')).toHaveAttribute('readonly');
    fireEvent.change(within(dialog).getByLabelText(/Tên hàng hóa/), { target: { value: 'Cám gà' } });
    fireEvent.change(within(dialog).getByLabelText(/Đơn vị/), { target: { value: '7' } });
    fireEvent.change(within(dialog).getByLabelText(/Giá tiền/), { target: { value: '125000,50' } });
    fireEvent.change(within(dialog).getByLabelText('Nhãn hiệu'), { target: { value: '9' } });
    fireEvent.change(within(dialog).getByLabelText('Chọn ảnh'), { target: { files: [new File(['image'], 'product.png', { type: 'image/png' })] } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu hàng hóa' }));
    await screen.findByRole('button', { name: 'Xem Cám gà' });
    expect(fileService.uploadFile).toHaveBeenCalledWith(expect.any(File), 'products');
    expect(service.createInventoryItem).toHaveBeenCalledWith({ warehouseId: 1, name: 'Cám gà', unitId: 7, brandId: 9, price: '125000.50', imageUrl: '/img/products/upload.png' });
    expect(screen.queryByText('SP_HIDDEN')).not.toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: /Mã hàng/ })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Xem Cám gà' }));
    dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByLabelText('Tên hàng hóa')).toHaveAttribute('readonly');
    fireEvent.click(within(dialog).getAllByRole('button', { name: 'Đóng' })[0]);
    fireEvent.click(screen.getByRole('button', { name: 'Sửa Cám gà' }));
    dialog = await screen.findByRole('dialog');
    await within(dialog).findByRole('option', { name: 'Kg (KG)' });
    fireEvent.change(within(dialog).getByLabelText(/Đơn vị/), { target: { value: '7' } });
    fireEvent.change(within(dialog).getByLabelText(/Giá tiền/), { target: { value: '250000' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu hàng hóa' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(service.updateInventoryItem).toHaveBeenCalledWith(1, expect.objectContaining({ price: '250000' }));
    expect(service.updateInventoryItem.mock.calls[0][1]).not.toHaveProperty('stock');
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa Cám gà' }));
    expect(service.deleteInventoryItem).not.toHaveBeenCalled();
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Xóa hàng hóa' }));
    await screen.findByText('Chưa có hàng hóa thuộc danh mục kho này.');
    expect(mocks.showToast).toHaveBeenCalledWith('Đã xóa hàng hóa.', 'success');
  });
  it('keeps form open and does not create an item if uploading fails', async () => {
    fileService.uploadFile.mockRejectedValue(new Error('Upload thất bại'));
    const dialog = await openCreate();
    fireEvent.change(within(dialog).getByLabelText(/Tên hàng hóa/), { target: { value: 'Cám gà' } });
    fireEvent.change(within(dialog).getByLabelText(/Đơn vị/), { target: { value: '7' } });
    fireEvent.change(within(dialog).getByLabelText(/Giá tiền/), { target: { value: '0' } });
    fireEvent.change(within(dialog).getByLabelText('Chọn ảnh'), { target: { files: [new File(['image'], 'product.png', { type: 'image/png' })] } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu hàng hóa' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Upload thất bại');
    expect(service.createInventoryItem).not.toHaveBeenCalled();
  });
  it('shows a weighted remaining-stock average and preserves original purchase history', async () => {
    const common = { warehouseId: 1, productId: 11, name: 'Cám gà', unitId: 7, unitName: 'Kg', brandName: 'Nhãn hiệu A' };
    items = [
      { ...common, id: 21, price: 300000, stock: 100, receipt: { invoiceCode: 'NH000001', importedDate: '2026-10-28', quantity: 100, unit: 'Kg', price: 300000 } },
      { ...common, id: 22, price: 400000, stock: 200, receipt: { invoiceCode: 'NH000002', importedDate: '2026-10-29', quantity: 200, unit: 'Kg', price: 400000 } }
    ];
    renderView();
    const expand = await screen.findByRole('button', { name: 'Mở lịch sử Cám gà' });
    expect(screen.getByText('1 hàng hóa')).toBeInTheDocument();
    expect(screen.getByText('300')).toBeInTheDocument();
    expect(screen.getByTitle('Giá bình quân theo số lượng còn tồn')).toHaveTextContent('366.667');
    expect(screen.queryByText('NH000001')).not.toBeInTheDocument();
    fireEvent.click(expand);
    expect(expand).toHaveAttribute('aria-expanded', 'true');
    const history = screen.getByRole('region', { name: 'Lịch sử nhập Cám gà' });
    expect(within(history).queryByRole('columnheader', { name: 'Chứng từ' })).not.toBeInTheDocument();
    expect(within(history).queryByRole('columnheader', { name: 'Còn lại' })).not.toBeInTheDocument();
    expect(within(history).getByText('28/10/2026')).toBeInTheDocument();
    expect(within(history).getAllByText(/300\.000/)).toHaveLength(1);
    fireEvent.click(within(history).getByRole('button', { name: 'Sửa Cám gà, dòng 2' }));
    const dialog = await screen.findByRole('dialog');
    await within(dialog).findByRole('option', { name: 'Kg (KG)' });
    fireEvent.change(within(dialog).getByLabelText(/Giá tiền/), { target: { value: '410000' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu hàng hóa' }));
    await waitFor(() => expect(service.updateInventoryItem).toHaveBeenCalledWith(22, expect.objectContaining({ price: '410000' })));
  });

  it('shows each incoming transfer on a merged lot without duplicating its remaining stock', async () => {
    items = [{ id: 21, warehouseId: 1, productId: 11, name: 'Cám gà', unitId: 7, unitName: 'Kg', price: 320000, stock: 5,
      receipts: [
        { sourceType: 'TRANSFER', voucherId: 1, importedDate: '2026-11-28', quantity: 7.125, unit: 'Kg', price: 320000 },
        { sourceType: 'TRANSFER', voucherId: 2, importedDate: '2026-11-29', quantity: 2.875, unit: 'Kg', price: 320000 },
      ],
    }];
    renderView();
    fireEvent.click(await screen.findByRole('button', { name: 'Mở lịch sử Cám gà' }));
    const history = within(screen.getByRole('region', { name: 'Lịch sử nhập Cám gà' }));
    expect(history.getByText('28/11/2026')).toBeInTheDocument();
    expect(history.getByText('29/11/2026')).toBeInTheDocument();
    expect(history.getByText('7,125 Kg')).toBeInTheDocument();
    expect(history.getByText('2,875 Kg')).toBeInTheDocument();
    expect(history.getAllByRole('row')).toHaveLength(3);
    expect(screen.getByText('1 hàng hóa')).toBeInTheDocument();
    expect(screen.getByTitle('Giá bình quân theo số lượng còn tồn')).toHaveTextContent('320.000');
  });

  it('uses creation date, stock and unit for legacy responses without receipt metadata', async () => {
    items = [{ id: 21, warehouseId: 1, productId: 11, name: 'Cám gà', unitId: 7, unitName: 'Kg', price: 323200, stock: 12.345,
      createdAt: '2026-11-27T08:30:00' }];
    renderView();
    fireEvent.click(await screen.findByRole('button', { name: 'Mở lịch sử Cám gà' }));
    const history = within(screen.getByRole('region', { name: 'Lịch sử nhập Cám gà' }));
    expect(history.getByText('27/11/2026')).toBeInTheDocument();
    expect(history.getByText('12,345 Kg')).toBeInTheDocument();
    expect(history.queryByText('—')).not.toBeInTheDocument();
  });

  it('renders incoming transfer events on mobile cards as well', async () => {
    const width = window.innerWidth;
    Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 390 });
    try {
      items = [{ id: 21, warehouseId: 1, productId: 11, name: 'Cám gà', unitName: 'Kg', price: 320000, stock: 2,
        receipts: [
          { sourceType: 'TRANSFER', importedDate: '2026-11-28', quantity: 3.5, unit: 'Kg', price: 320000 },
          { sourceType: 'TRANSFER', importedDate: '2026-11-29', quantity: 1.25, unit: 'Kg', price: 320000 },
        ] }];
      renderView();
      fireEvent.click(await screen.findByRole('button', { name: 'Xem 2 đợt nhập' }));
      const history = within(screen.getByRole('region', { name: 'Lịch sử nhập Cám gà' }));
      expect(history.getByText('28/11/2026')).toBeInTheDocument();
      expect(history.getByText(/3,5 Kg/)).toBeInTheDocument();
      expect(history.getByText('29/11/2026')).toBeInTheDocument();
      expect(history.getByText(/1,25 Kg/)).toBeInTheDocument();
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: width });
    }
  });
  it('recalculates the summary after deleting a depleted receipt and keeps the remaining lot', async () => {
    const common = { warehouseId: 1, productId: 11, name: 'Cám gà', unitId: 7, unitName: 'Kg' };
    items = [
      { ...common, id: 21, stock: 0, price: 335000, receipt: { quantity: 10, price: 335000 } },
      { ...common, id: 22, stock: 200, price: 345000, receipt: { quantity: 200, price: 345000 } },
    ];
    renderView();
    fireEvent.click(await screen.findByRole('button', { name: 'Mở lịch sử Cám gà' }));
    expect(screen.getByTitle('Giá bình quân theo số lượng còn tồn')).toHaveTextContent('345.000');
    fireEvent.click(screen.getByRole('button', { name: 'Xóa Cám gà, dòng 1' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Xóa hàng hóa' }));
    await waitFor(() => expect(service.deleteInventoryItem).toHaveBeenCalledWith(21));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(screen.getByTitle('Giá bình quân theo số lượng còn tồn')).toHaveTextContent('345.000');
    expect(items).toHaveLength(1);
    expect(items[0].id).toBe(22);
  });
  it('does not expose mutation buttons to workers', async () => {
    mocks.role = 'ROLE_FARM_WORKER'; renderView();
    await screen.findByRole('button', { name: 'Kho cám' });
    expect(screen.queryByRole('button', { name: 'Tạo hàng hóa' })).not.toBeInTheDocument();
  });
});
