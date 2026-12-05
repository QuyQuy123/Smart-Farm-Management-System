// src/__tests__/internalStock.test.jsx
import React from 'react';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { InternalStockView } from '../features/farmshift/InternalStockView';
import { PrintableInternalVoucher } from '../features/farmshift/PrintableInternalVoucher';
import * as stockService from '../services/internalStockService';
import * as warehouseService from '../services/warehouseCategoryService';
import * as inventoryService from '../services/inventoryItemService';
import { api } from '../utils/api';

const mocks = vi.hoisted(() => ({
  showToast: vi.fn(),
  refresh: null,
  currentUser: { role: 'ROLE_FARM_OWNER' }
}));

vi.mock('../layouts/FarmShiftLayout', () => ({
  FarmShiftLayout: ({ pageTitle, children }) => (
    <div data-testid="layout">
      <h1 data-testid="layout-h1">{pageTitle}</h1>
      <div data-testid="layout-body">{children}</div>
    </div>
  )
}));

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({ user: mocks.currentUser })
}));

vi.mock('../context/NotificationContext', () => ({
  useNotification: () => ({ showToast: mocks.showToast })
}));

vi.mock('../hooks/useRealtimeRefresh', () => ({
  useRealtimeRefresh: (_prefixes, callback) => { mocks.refresh = callback; }
}));

vi.mock('../utils/api', () => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn()
  }
}));

vi.mock('../services/internalStockService', () => ({
  listInternalStockCategories: vi.fn(),
  createInternalStockCategory: vi.fn(),
  updateInternalStockCategory: vi.fn(),
  deleteInternalStockCategory: vi.fn(),
  listInternalStockVouchers: vi.fn(),
  getInternalStockVoucher: vi.fn(),
  createInternalStockVoucher: vi.fn(),
  cancelInternalStockVoucher: vi.fn(),
  INTERNAL_STOCK_TYPES: { EXPORT: 'Xuất kho', TRANSFER: 'Chuyển kho' },
  INTERNAL_STOCK_STATUS: { COMPLETED: 'Đã hoàn thành', CANCELLED: 'Đã hủy' }
}));

vi.mock('../services/warehouseCategoryService', () => ({
  listWarehouseCategories: vi.fn()
}));

vi.mock('../services/inventoryItemService', () => ({
  listInventoryItems: vi.fn(),
  listAllInventoryItems: vi.fn()
}));

beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
});

describe('InternalStockView workspace', () => {
  const sampleCategories = [
    { id: 1, movementType: 'EXPORT', name: 'Xuất hủy', isSystem: true, voucherCount: 2, createdAt: '2026-10-19T08:00:00' },
    { id: 3, movementType: 'TRANSFER', name: 'Chuyển kho nội bộ', isSystem: true, voucherCount: 1, createdAt: '2026-10-19T08:00:00' }
  ];

  const sampleWarehouses = [
    { id: 10, name: 'Kho Cám & Thức ăn' },
    { id: 20, name: 'Kho Thuốc & Vắc-xin' }
  ];

  const sampleInventory = [
    { id: 101, warehouseId: 10, productId: 1, productName: 'Cám gà thịt De Heus 2012', unitName: 'Bao 25kg', stock: 50, price: 342000 },
    { id: 102, warehouseId: 10, productId: 2, productName: 'Ngô hạt nghiền', unitName: 'Kg', stock: 1000, price: 7800 }
  ];

  const sampleVouchers = [
    {
      id: 501,
      code: 'XK000001',
      movementType: 'EXPORT',
      categoryName: 'Xuất hủy',
      sourceWarehouseName: 'Kho Cám & Thức ăn',
      targetWarehouseName: null,
      cycleName: 'Lứa 1',
      totalAmount: 342000,
      createdBy: 'Trần Kế Toán',
      date: '2026-10-27',
      status: 'COMPLETED',
      items: [
        { id: 1, inventoryItemId: 101, productName: 'Cám gà thịt De Heus 2012', unitName: 'Bao 25kg', quantity: 1, unitPrice: 342000, amount: 342000, note: 'Hỏng do ẩm' }
      ]
    }
  ];

  beforeEach(() => {
    vi.clearAllMocks();
    mocks.currentUser = { role: 'ROLE_FARM_OWNER' };
    stockService.listInternalStockCategories.mockResolvedValue(sampleCategories);
    warehouseService.listWarehouseCategories.mockResolvedValue(sampleWarehouses);
    inventoryService.listInventoryItems.mockResolvedValue(sampleInventory);
    inventoryService.listAllInventoryItems.mockResolvedValue(sampleInventory);
    api.get.mockResolvedValue({ data: { data: [{ id: 1, name: 'Chuồng A1', activeCycleId: 1 }] } });
    stockService.listInternalStockVouchers.mockResolvedValue({
      content: sampleVouchers,
      totalElements: 1,
      totalPages: 1
    });
  });

  const openCreate = async (type = 'EXPORT') => {
    render(<InternalStockView />);
    fireEvent.click(screen.getByRole('button', { name: /^Tạo phiếu$/i }));
    if (type === 'TRANSFER') fireEvent.click(screen.getByRole('button', { name: /Chuyển kho/i }));
    await within(screen.getByLabelText(/Kho xuất/i)).findByRole('option', { name: 'Kho Cám & Thức ăn' });
    fireEvent.change(screen.getByLabelText(/Kho xuất/i), { target: { value: '10' } });
    await waitFor(() => expect(screen.getByLabelText('Chọn hàng hóa dòng 1')).toBeEnabled());
  };

  const selectProduct = async (row = 1, name = /Cám gà thịt/) => {
    const select = screen.getByLabelText(`Chọn hàng hóa dòng ${row}`);
    const option = await within(select).findByRole('option', { name });
    fireEvent.change(select, { target: { value: option.value } });
  };

  it('only groups positive lots in the source warehouse and requires a choice between multiple lots', async () => {
    stockService.createInternalStockVoucher.mockResolvedValue(sampleVouchers[0]);
    inventoryService.listInventoryItems.mockResolvedValue([
      { ...sampleInventory[0], stock: 3, code: 'LO-A', receipt: { importedDate: '2026-11-01' } },
      { ...sampleInventory[0], id: 103, stock: 7, code: 'LO-B', price: 350000, createdAt: '2026-11-02T08:00:00' },
      { ...sampleInventory[0], id: 104, stock: 0, code: 'HET-TON' },
      { ...sampleInventory[0], id: 105, warehouseId: 20, stock: 99, productName: 'Hàng kho khác' },
      { ...sampleInventory[1], stock: 0 },
    ]);
    await openCreate();
    const products = screen.getByLabelText('Chọn hàng hóa dòng 1');
    expect(within(products).getAllByRole('option')).toHaveLength(2);
    expect(products).toHaveTextContent('Tồn: 10 Bao 25kg');
    expect(products).not.toHaveTextContent('Ngô hạt nghiền');
    expect(products).not.toHaveTextContent('Hàng kho khác');
    await selectProduct();
    const lots = screen.getByLabelText('Chọn lô dòng 1');
    expect(lots).toHaveValue('');
    expect(within(lots).getAllByRole('option')).toHaveLength(3);
    expect(lots).toHaveTextContent('LO-A · Tồn: 3 Bao 25kg · Ngày nhập: 01/11/2026');
    expect(lots).toHaveTextContent('LO-B · Tồn: 7 Bao 25kg · Ngày nhập: 02/11/2026');
    expect(lots).not.toHaveTextContent('HET-TON');
    expect(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ })).toBeDisabled();
    fireEvent.change(lots, { target: { value: '103' } });
    expect(screen.getByLabelText('Đơn giá dòng 1')).toHaveValue('350.000');
    fireEvent.change(screen.getByLabelText('Số lượng dòng 1'), { target: { value: '8' } });
    expect(screen.getByRole('alert')).toHaveTextContent('Số lượng xuất kho vượt quá số lượng tồn kho khả dụng hiện tại.');
    fireEvent.change(screen.getByLabelText('Số lượng dòng 1'), { target: { value: '7' } });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ })).toBeEnabled();
    fireEvent.change(screen.getByLabelText(/Lý do xuất kho/), { target: { value: '1' } });
    fireEvent.click(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ }));
    await waitFor(() => expect(stockService.createInternalStockVoucher).toHaveBeenCalledWith(expect.objectContaining({
      items: [expect.objectContaining({ productId: 1, inventoryItemId: 103, quantity: 7, unitPrice: 350000 })],
    })));
  });

  it.each(['EXPORT', 'TRANSFER'])('auto-selects a sole lot and submits its real IDs for %s', async type => {
    stockService.createInternalStockVoucher.mockResolvedValue(sampleVouchers[0]);
    await openCreate(type);
    await selectProduct();
    expect(screen.getByLabelText('Chọn lô dòng 1')).toHaveValue('101');
    fireEvent.change(screen.getByLabelText(/Lý do (xuất|chuyển) kho/), { target: { value: type === 'EXPORT' ? '1' : '3' } });
    if (type === 'TRANSFER') fireEvent.change(screen.getByLabelText(/Kho nhập/), { target: { value: '20' } });
    fireEvent.change(screen.getByLabelText('Số lượng dòng 1'), { target: { value: '2' } });
    fireEvent.click(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ }));
    await waitFor(() => expect(stockService.createInternalStockVoucher).toHaveBeenCalledWith(expect.objectContaining({
      movementType: type, sourceWarehouseId: 10, targetWarehouseId: type === 'TRANSFER' ? 20 : null,
      items: [expect.objectContaining({ productId: 1, inventoryItemId: 101, quantity: 2, unitPrice: 342000 })],
    })));
  });

  it('checks the total across rows using the same lot and revalidates after remote stock changes', async () => {
    await openCreate();
    await selectProduct();
    fireEvent.change(screen.getByLabelText('Số lượng dòng 1'), { target: { value: '30' } });
    fireEvent.click(screen.getByRole('button', { name: /Thêm hàng hóa/ }));
    await selectProduct(2);
    fireEvent.change(screen.getByLabelText('Số lượng dòng 2'), { target: { value: '30' } });
    expect(screen.getAllByRole('alert')).toHaveLength(2);
    expect(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ })).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Số lượng dòng 2'), { target: { value: '20' } });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    fireEvent.click(screen.getAllByRole('button', { name: 'Tất cả' })[1]);
    expect(screen.getByLabelText('Số lượng dòng 2')).toHaveValue(20);
    inventoryService.listInventoryItems.mockResolvedValue([{ ...sampleInventory[0], stock: 10 }]);
    await act(async () => mocks.refresh());
    await waitFor(() => expect(screen.getAllByRole('alert')).toHaveLength(2));
    expect(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ })).toBeDisabled();
    inventoryService.listInventoryItems.mockResolvedValue([{ ...sampleInventory[0], stock: 0 }]);
    await act(async () => mocks.refresh());
    await waitFor(() => expect(screen.getByLabelText('Chọn hàng hóa dòng 1')).toHaveValue(''));
    expect(screen.getByLabelText('Chọn lô dòng 1')).toBeDisabled();
    expect(screen.getAllByRole('alert')[0]).toHaveTextContent('Lô đã hết tồn');
  });

  it('clears selections when changing warehouses and ignores late responses for a previous warehouse', async () => {
    await openCreate();
    await selectProduct();
    let resolveOldRequest;
    inventoryService.listInventoryItems.mockImplementation(warehouseId => warehouseId === '10'
      ? new Promise(resolve => { resolveOldRequest = resolve; })
      : Promise.resolve([{ ...sampleInventory[1], warehouseId: 20 }]));
    act(() => mocks.refresh());
    await waitFor(() => expect(resolveOldRequest).toBeTypeOf('function'));
    fireEvent.change(screen.getByLabelText(/Kho xuất/), { target: { value: '20' } });
    await waitFor(() => expect(screen.getByLabelText('Chọn hàng hóa dòng 1')).toBeEnabled());
    expect(screen.getByLabelText('Chọn hàng hóa dòng 1')).toHaveValue('');
    expect(screen.queryByLabelText('Chọn lô dòng 1')).not.toBeInTheDocument();
    await act(async () => resolveOldRequest(sampleInventory));
    const products = screen.getByLabelText('Chọn hàng hóa dòng 1');
    expect(products).not.toHaveTextContent('Cám gà thịt');
    expect(products).toHaveTextContent('Ngô hạt nghiền');
    expect(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ })).toBeDisabled();
  });

  it('keeps different units separate and validates fractional stock without rounding exports above stock', async () => {
    inventoryService.listInventoryItems.mockResolvedValue([
      { ...sampleInventory[0], stock: 0.3001, unitId: 5 },
      { ...sampleInventory[0], id: 103, stock: 10, unitId: 6, unitName: 'Kg' },
    ]);
    await openCreate();
    const products = screen.getByLabelText('Chọn hàng hóa dòng 1');
    expect(within(products).getAllByRole('option')).toHaveLength(3);
    await selectProduct(1, /Bao 25kg/);
    fireEvent.click(screen.getByRole('button', { name: 'Tất cả' }));
    expect(screen.getByLabelText('Số lượng dòng 1')).toHaveValue(0.3);
    fireEvent.change(screen.getByLabelText('Số lượng dòng 1'), { target: { value: '0.3001' } });
    expect(screen.getByRole('alert')).toHaveTextContent('3 chữ số thập phân');
    fireEvent.change(screen.getByLabelText('Số lượng dòng 1'), { target: { value: '0.1' } });
    fireEvent.click(screen.getByRole('button', { name: /Thêm hàng hóa/ }));
    await selectProduct(2, /Bao 25kg/);
    fireEvent.change(screen.getByLabelText('Số lượng dòng 2'), { target: { value: '0.2' } });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('uses the same lot flow for workers without displaying financial values', async () => {
    mocks.currentUser = { role: 'ROLE_FARM_WORKER' };
    inventoryService.listInventoryItems.mockResolvedValue([{ ...sampleInventory[0], price: null }]);
    stockService.createInternalStockVoucher.mockResolvedValue(sampleVouchers[0]);
    await openCreate();
    await selectProduct();
    expect(screen.getByLabelText('Chọn lô dòng 1')).toHaveValue('101');
    expect(screen.queryByLabelText('Đơn giá dòng 1')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Chọn lô dòng 1')).not.toHaveTextContent('342.000');
    fireEvent.change(screen.getByLabelText(/Lý do xuất kho/), { target: { value: '1' } });
    fireEvent.click(screen.getByRole('button', { name: /Lưu & Tạo phiếu/ }));
    await waitFor(() => expect(stockService.createInternalStockVoucher).toHaveBeenCalledWith(expect.objectContaining({
      items: [expect.objectContaining({ inventoryItemId: 101, unitPrice: null })],
    })));
  });

  it('paginates vouchers in groups of eight without showing a code column', async () => {
    const all = Array.from({ length: 9 }, (_, i) => ({ ...sampleVouchers[0], id: 501 + i, code: `TEST${i}` }));
    stockService.listInternalStockVouchers.mockImplementation(async ({ page, size }) => ({
      content: all.slice(page * size, (page + 1) * size), totalElements: 9, totalPages: 2,
    }));
    render(<InternalStockView />);
    await screen.findByRole('button', { name: 'Xem chi tiết TEST0' });
    expect(screen.queryByRole('columnheader', { name: 'Mã phiếu' })).not.toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /^Xem chi tiết TEST/ })).toHaveLength(8);
    expect(stockService.listInternalStockVouchers).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 8 }));
    fireEvent.click(screen.getByRole('button', { name: /Sau/ }));
    await screen.findByRole('button', { name: 'Xem chi tiết TEST8' });
    expect(screen.getAllByRole('button', { name: /^Xem chi tiết TEST/ })).toHaveLength(1);
    expect(stockService.listInternalStockVouchers).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1, size: 8 }));
    fireEvent.click(screen.getByRole('button', { name: /Trước/ }));
    await screen.findByRole('button', { name: 'Xem chi tiết TEST0' });
    expect(screen.getAllByRole('button', { name: /^Xem chi tiết TEST/ })).toHaveLength(8);
  });

  it('renders the 3 main tabs and displays the vouchers list by default', async () => {
    render(<InternalStockView />);

    expect(screen.getByRole('button', { name: /^Tạo phiếu$/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Danh sách phiếu/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Danh mục/i })).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Xem chi tiết XK000001' })).toBeInTheDocument();
      expect(screen.getAllByText('Kho Cám & Thức ăn').length).toBeGreaterThanOrEqual(1);
      expect(screen.getByText(/342\.000 đ/)).toBeInTheDocument();
    });
  });

  it('delegates the single h1 heading to FarmShiftLayout across all tabs and print preview without rendering duplicate h1 tags', async () => {
    const printSpy = vi.spyOn(window, 'print').mockImplementation(() => {});
    try {
      render(<InternalStockView />);

      await waitFor(() => {
        expect(screen.getByRole('button', { name: 'Xem chi tiết XK000001' })).toBeInTheDocument();
      });

      const assertSingleH1 = () => {
        const allH1s = screen.getAllByRole('heading', { level: 1 });
        expect(allH1s).toHaveLength(1);
        expect(allH1s[0]).toHaveTextContent('Xuất nhập nội bộ');
        expect(within(screen.getByTestId('layout-body')).queryAllByRole('heading', { level: 1 })).toHaveLength(0);
      };

      assertSingleH1();
      expect(screen.getByText(/Quản lý điều chuyển thức ăn/i)).toBeInTheDocument();

      // Trigger Print Voucher (mounts PrintableInternalVoucher portal in document.body)
      expect(screen.queryByRole('button', { name: 'In phiếu XK000001' })).not.toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: 'Xem chi tiết XK000001' }));
      fireEvent.click(await screen.findByRole('button', { name: 'In phiếu A4' }));
      await waitFor(() => {
        expect(document.getElementById('farmshift-printable-voucher')).toBeInTheDocument();
      });
      assertSingleH1();

      // Switch through Tab 1 (Tạo phiếu) and Tab 3 (Danh mục)
      fireEvent.click(screen.getByRole('button', { name: /^Tạo phiếu$/i }));
      assertSingleH1();

      fireEvent.click(screen.getByRole('button', { name: /Danh mục/i }));
      assertSingleH1();
    } finally {
      printSpy.mockRestore();
    }
  });

  it('masks financial fields for ROLE_FARM_WORKER in the voucher list', async () => {
    mocks.currentUser = { role: 'ROLE_FARM_WORKER' };
    render(<InternalStockView />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Xem chi tiết XK000001' })).toBeInTheDocument();
    });

    // The financial amount should be masked to '—'
    const rows = screen.getAllByRole('row');
    const voucherRow = rows.find(r => within(r).queryByRole('button', { name: 'Xem chi tiết XK000001' }));
    expect(within(voucherRow).getAllByText('—').length).toBeGreaterThanOrEqual(1);
    expect(within(voucherRow).queryByText(/342\.000 đ/)).not.toBeInTheDocument();
  });

  it('performs inline stock validation MSG27 when quantity exceeds available stock', async () => {
    render(<InternalStockView />);

    // Switch to Tab 1: Tạo phiếu
    fireEvent.click(screen.getByRole('button', { name: /^Tạo phiếu$/i }));

    // Select source warehouse
    await waitFor(() => {
      expect(screen.getByLabelText(/Kho xuất/i)).toBeInTheDocument();
    });
    fireEvent.change(screen.getByLabelText(/Kho xuất/i), { target: { value: '10' } });

    // Select product item
    await waitFor(() => {
      expect(inventoryService.listInventoryItems).toHaveBeenCalledWith('10', true);
    });

    const productSelect = screen.getByLabelText(/Chọn hàng hóa dòng 1/i);
    fireEvent.change(productSelect, { target: { value: within(productSelect).getByRole('option', { name: /Cám gà thịt/ }).value } });

    // Stock for item 101 is 50. Input quantity = 999 to trigger MSG27
    const qtyInput = screen.getByLabelText(/Số lượng dòng 1/i);
    fireEvent.change(qtyInput, { target: { value: '999' } });

    // Assert MSG27 appears inline
    await waitFor(() => {
      const errorMsg = screen.getByRole('alert');
      expect(errorMsg).toHaveTextContent('Số lượng xuất kho vượt quá số lượng tồn kho khả dụng hiện tại.');
    });

    // Verify submit button is disabled
    const submitBtn = screen.getByRole('button', { name: /Lưu & Tạo phiếu/i });
    expect(submitBtn).toBeDisabled();

    // Fix quantity to 10 (<= 50)
    fireEvent.change(qtyInput, { target: { value: '10' } });

    await waitFor(() => {
      expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });
  });

  it('navigates to Tab 3 (Danh mục) and displays only EXPORT and TRANSFER options without IMPORT', async () => {
    render(<InternalStockView />);

    // Filter dropdown in Tab 2 should not contain Nhập kho
    const filterSelect = screen.getByLabelText(/Lọc theo loại phiếu/i);
    expect(within(filterSelect).queryByText('Nhập kho')).not.toBeInTheDocument();
    expect(within(filterSelect).getByText('Xuất kho')).toBeInTheDocument();
    expect(within(filterSelect).getByText('Chuyển kho')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Danh mục/i }));

    await waitFor(() => {
      expect(screen.getByText('Xuất hủy')).toBeInTheDocument();
      expect(screen.getByText('Chuyển kho nội bộ')).toBeInTheDocument();
    });
    expect(screen.queryByText('Nhập đầu kì')).not.toBeInTheDocument();

    // System badge should be visible for system categories
    const systemBadges = screen.getAllByText('Hệ thống');
    expect(systemBadges.length).toBeGreaterThanOrEqual(1);

    // Delete button for system category should be disabled
    const deleteBtn = screen.getByRole('button', { name: /Xóa Xuất hủy/i });
    expect(deleteBtn).toBeDisabled();

    // Category creation modal should only expose EXPORT and TRANSFER
    fireEvent.click(screen.getByRole('button', { name: /Thêm lý do mới/i }));
    const catTypeSelect = screen.getByLabelText(/Áp dụng cho loại phiếu/i);
    const options = within(catTypeSelect).getAllByRole('option');
    expect(options.map(o => o.value)).toEqual(['EXPORT', 'TRANSFER']);
  });

  it('renders PrintableInternalVoucher with standard A4 header and items without using h1', () => {
    const voucher = sampleVouchers[0];
    const { container } = render(
      <PrintableInternalVoucher voucher={voucher} onScreenPreview={true} />
    );

    expect(container.querySelectorAll('h1')).toHaveLength(0);
    expect(within(container).getByRole('heading', { level: 2 })).toHaveTextContent('PHIẾU XUẤT KHO NỘI BỘ');
    expect(container).toHaveTextContent('TRANG TRẠI MIỀN BÍNH');
    expect(container).toHaveTextContent('PHIẾU XUẤT KHO NỘI BỘ');
    expect(container).toHaveTextContent('XK000001');
    expect(container).toHaveTextContent('Cám gà thịt De Heus 2012');
    expect(container).toHaveTextContent('Người lập phiếu');
    expect(container).toHaveTextContent('Thủ kho');
  });
});
