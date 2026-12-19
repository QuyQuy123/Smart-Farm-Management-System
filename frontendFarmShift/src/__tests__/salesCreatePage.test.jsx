import React from 'react';
import { beforeAll, afterAll, beforeEach, expect, it, vi } from 'vitest';
import { render, screen, fireEvent, within, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { SalesView } from '../features/farmshift/SalesView';
import { extractWeightSlip, confirmWeightSlip } from '../services/weightSlipService';
import { createSalesOrder, updateSalesOrder, listSalesCustomers, listSalesOrders, paySalesOrders } from '../services/salesCustomerService';
import { listBarns } from '../services/farmAreaService';
import { listCycles, getCycle } from '../services/cycleService';

vi.mock('../layouts/FarmShiftLayout', () => ({ FarmShiftLayout: ({ children, actions }) => <main>{actions}{children}</main> }));
vi.mock('../context/AuthContext', () => ({ useAuth: () => ({ user: { email: 'owner@test.local', role: 'ROLE_FARM_OWNER' } }) }));
vi.mock('../services/localSalesStorage', () => ({ readLocalSales: () => [] }));
vi.mock('../services/salesCustomerService', () => ({ listSalesCustomers: vi.fn(async () => []), listSalesOrders: vi.fn(async () => []), createSalesOrder: vi.fn(), updateSalesOrder: vi.fn(), paySalesOrders: vi.fn() }));
vi.mock('../services/farmAreaService', () => ({ listBarns: vi.fn(async () => [{ id: 1, name: 'Chuồng A', areaName: 'Khu A' }]) }));
vi.mock('../services/cycleService', () => ({ listCycles: vi.fn(async () => [{ id: 2, code: 'L000002' }]), getCycle: vi.fn(async () => ({ flocks: [] })) }));
vi.mock('../features/farmshift/SalesInvoiceTemplate', () => ({ SalesInvoiceTemplate: () => null }));
vi.mock('../services/weightSlipService', () => ({ extractWeightSlip: vi.fn(), confirmWeightSlip: vi.fn(), previewWeightSlip: vi.fn() }));
const objectUrl = Object.getOwnPropertyDescriptor(URL, 'createObjectURL');
const revokeUrl = Object.getOwnPropertyDescriptor(URL, 'revokeObjectURL');
beforeAll(() => {
  Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: () => 'blob:weight-slip' });
  Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: vi.fn() });
});
afterAll(() => {
  if (objectUrl) Object.defineProperty(URL, 'createObjectURL', objectUrl); else delete URL.createObjectURL;
  if (revokeUrl) Object.defineProperty(URL, 'revokeObjectURL', revokeUrl); else delete URL.revokeObjectURL;
});
beforeEach(() => {
  vi.clearAllMocks();
  listBarns.mockResolvedValue([{ id: 1, name: 'Chuồng A', areaName: 'Khu A' }]);
  listCycles.mockResolvedValue([{ id: 2, code: 'L000002' }]);
  getCycle.mockResolvedValue({ flocks: [] });
  extractWeightSlip.mockReset(); confirmWeightSlip.mockReset();
  createSalesOrder.mockImplementation(async body => ({ ...body, code: 'BH001', totalAmount: 1000 }));
});

const multiFlocks = [
  { id: 11, code: 'H0011', name: 'Gà trống', quantity: 423, status: 'ACTIVE', gender: 'MALE' },
  { id: 12, code: 'H0012', name: 'Gà mái', quantity: 931, status: 'ACTIVE', gender: 'FEMALE' },
  { id: 13, code: 'H0013', name: 'Gà xô', quantity: 546, status: 'ACTIVE', gender: 'MIXED' },
];
async function openMultiLineSale(flocks = multiFlocks) {
  getCycle.mockResolvedValue({ metrics: { currentQuantity: flocks.reduce((sum, flock) => sum + flock.quantity, 0) }, flocks });
  render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
  const option = await screen.findByRole('option', { name: 'Khu A - Chuồng A - L000002' });
  fireEvent.change(option.closest('select'), { target: { value: '2' } });
  await screen.findByRole('option', { name: /^Mái \(Còn/ });
  fireEvent.change(screen.getAllByRole('textbox')[0], { target: { value: 'Khách nhiều đàn' } });
  fireEvent.change(screen.getByLabelText(/Số điện thoại/), { target: { value: '0912345678' } });
  fireEvent.change(screen.getByLabelText(/Địa chỉ/), { target: { value: 'Hà Nội' } });
}
function fillSalesLine(index, flockId, quantity, weight, price) {
  const row = within(screen.getByRole('group', { name: `Dòng xuất bán ${index}` }));
  fireEvent.change(row.getByLabelText('Đàn xuất bán'), { target: { value: [...row.getByLabelText('Đàn xuất bán').options].some(option => option.value === flockId) ? flockId : ({ 11: 'gender:MALE', 12: 'gender:FEMALE', 13: 'gender:MIXED' }[flockId] || flockId) } });
  fireEvent.change(row.getByPlaceholderText('VD: 1000'), { target: { value: String(quantity) } });
  fireEvent.change(row.getByPlaceholderText('VD: 2150'), { target: { value: String(weight) } });
  fireEvent.change(row.getByPlaceholderText('VD: 78.000'), { target: { value: String(price) } });
}
it('saves male and female lines as one order with separate weights and prices', async () => {
  await openMultiLineSale();
  fillSalesLine(1, '11', 100, 200, 60000);
  fireEvent.click(screen.getByRole('button', { name: 'Thêm dòng xuất bán' }));
  fillSalesLine(2, '12', 200, 350, 50000);
  expect(screen.getByRole('group', { name: 'Dòng xuất bán 1' })).toHaveTextContent('12.000.000 đ');
  expect(screen.getByRole('group', { name: 'Dòng xuất bán 2' })).toHaveTextContent('17.500.000 đ');
  fireEvent.click(screen.getByRole('button', { name: 'Lưu đơn bán' }));
  await waitFor(() => expect(createSalesOrder).toHaveBeenCalledWith(expect.objectContaining({ quantity: 300, totalWeight: 550, flockId: null,
    items: [expect.objectContaining({ flockId: null, gender: 'MALE', quantity: 100, totalWeight: 200, unitPrice: 60000 }),
      expect.objectContaining({ flockId: null, gender: 'FEMALE', quantity: 200, totalWeight: 350, unitPrice: 50000 })] })));
});
it('fills all from the remaining flock stock after reserving other lines and can remove the first line', async () => {
  await openMultiLineSale(); fillSalesLine(1, '11', 100, 200, 60000);
  fireEvent.click(screen.getByRole('button', { name: 'Thêm dòng xuất bán' }));
  fillSalesLine(2, '11', 1, 20, 50000);
  const second = within(screen.getByRole('group', { name: 'Dòng xuất bán 2' }));
  fireEvent.click(second.getByRole('button', { name: 'Tất cả' }));
  expect(second.getByPlaceholderText('VD: 1000')).toHaveValue(323);
  fireEvent.click(screen.getByRole('button', { name: 'Xóa dòng xuất bán 1' }));
  expect(screen.queryByRole('group', { name: 'Dòng xuất bán 2' })).not.toBeInTheDocument();
  expect(screen.getByPlaceholderText('VD: 1000')).toHaveValue(323);
  expect(screen.getByPlaceholderText('VD: 78.000')).toHaveValue('50.000');
});
it('blocks repeated flock lines exceeding cumulative stock', async () => {
  await openMultiLineSale(); fillSalesLine(1, '11', 400, 800, 60000);
  fireEvent.click(screen.getByRole('button', { name: 'Thêm dòng xuất bán' }));
  fillSalesLine(2, '11', 24, 48, 50000);
  fireEvent.click(screen.getByRole('button', { name: 'Lưu đơn bán' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('vượt tồn');
  expect(createSalesOrder).not.toHaveBeenCalled();
});
it('loads persisted detail lines when editing and saves them together', async () => {
  const saved = { id: 'multi-edit', code: 'BH-MULTI-EDIT', customer: 'Khách sửa', phone: '0912345678', address: 'Hà Nội',
    date: '2026-11-29', flock: 'Khu A - Chuồng A - L000002', cycleId: 2, quantity: 300, totalWeight: 550, unitPrice: 53636.36, totalAmount: 29500000, paidAmount: 29500000,
    items: [{ flockId: 11, quantity: 100, totalWeight: 200, unitPrice: 60000 }, { flockId: 12, quantity: 200, totalWeight: 350, unitPrice: 50000 }] };
  listSalesOrders.mockResolvedValueOnce([saved]);
  getCycle.mockResolvedValue({ metrics: { currentQuantity: 1600 }, flocks: multiFlocks });
  updateSalesOrder.mockImplementation(async (_id, body) => ({ ...body, code: saved.code, totalAmount: 29500000 }));
  render(<MemoryRouter initialEntries={['/sales?tab=orders']}><SalesView /></MemoryRouter>);
  await screen.findByText(saved.code);
  fireEvent.click(screen.getByRole('button', { name: `Sửa hóa đơn ${saved.code}` }));
  const dialog = await screen.findByRole('dialog');
  expect(within(dialog).getByRole('group', { name: 'Dòng xuất bán 1' })).toHaveTextContent('12.000.000 đ');
  expect(within(dialog).getByRole('group', { name: 'Dòng xuất bán 2' })).toHaveTextContent('17.500.000 đ');
  await waitFor(() => expect(within(dialog).getByRole('button', { name: 'Lưu thay đổi' })).toBeEnabled());
  fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }));
  await waitFor(() => expect(updateSalesOrder).toHaveBeenCalledWith(saved.id, expect.objectContaining({ items: expect.arrayContaining([
    expect.objectContaining({ flockId: 11, quantity: 100 }), expect.objectContaining({ flockId: 12, quantity: 200 })]) })));
});
it('preserves the legacy single-line contract when editing an old unlinked sale', async () => {
  const saved = { id: 'legacy-unlinked', code: 'BH-LEGACY', customer: 'Khách cũ', phone: '0912345678', address: 'Hà Nội',
    date: '2026-11-29', flock: 'Khu cũ - Chuồng cũ', quantity: 10, totalWeight: 20, unitPrice: 50000, totalAmount: 1000000, paidAmount: 1000000 };
  listSalesOrders.mockResolvedValueOnce([saved]);
  updateSalesOrder.mockImplementation(async (_id, body) => ({ ...saved, ...body }));
  render(<MemoryRouter initialEntries={['/sales?tab=orders']}><SalesView /></MemoryRouter>);
  await screen.findByText(saved.code);
  fireEvent.click(screen.getByRole('button', { name: `Sửa hóa đơn ${saved.code}` }));
  const dialog = await screen.findByRole('dialog');
  await waitFor(() => expect(within(dialog).getByRole('button', { name: 'Lưu thay đổi' })).toBeEnabled());
  fireEvent.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }));
  await waitFor(() => expect(updateSalesOrder).toHaveBeenCalled());
  expect(updateSalesOrder.mock.lastCall[1]).not.toHaveProperty('items');
  expect(updateSalesOrder.mock.lastCall[1]).toEqual(expect.objectContaining({ quantity: 10, totalWeight: 20, unitPrice: 50000 }));
});

it('opens the create form as page content and returns to the order list after saving', async () => {
  render(<MemoryRouter initialEntries={['/sales']}><SalesView /></MemoryRouter>);
  expect(screen.getAllByRole('button', { name: 'Tạo đơn bán hàng' })).toHaveLength(1);
  fireEvent.click(screen.getByRole('button', { name: 'Tạo đơn bán hàng' }));
  const form = await screen.findByRole('region', { name: 'Tạo đơn bán hàng' });
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  await within(form).findByRole('option', { name: 'Khu A - Chuồng A - L000002' });
  fireEvent.change(within(form).getAllByRole('textbox')[0], { target: { value: 'Người mua mới' } });
  fireEvent.change(within(form).getByLabelText(/Số điện thoại/), { target: { value: '0912345678' } });
  fireEvent.change(within(form).getByLabelText(/Địa chỉ/), { target: { value: 'Hà Nội' } });
  fireEvent.change(within(form).getAllByRole('combobox')[0], { target: { value: '2' } });
  fireEvent.change(within(form).getByPlaceholderText('VD: 1000'), { target: { value: '10' } });
  fireEvent.change(within(form).getByPlaceholderText('VD: 2150'), { target: { value: '20' } });
  fireEvent.change(within(form).getByPlaceholderText('VD: 78.000'), { target: { value: '50000' } });
  await waitFor(() => expect(within(form).getByRole('button', { name: 'Lưu đơn bán' })).toBeEnabled());
  fireEvent.click(within(form).getByRole('button', { name: 'Lưu đơn bán' }));
  await waitFor(() => expect(createSalesOrder).toHaveBeenCalledWith(expect.objectContaining({ customer: 'Người mua mới', quantity: 10, totalWeight: 20, unitPrice: 50000 })));
  await screen.findByText('BH001');
  expect(screen.queryByRole('region', { name: 'Tạo đơn bán hàng' })).not.toBeInTheDocument();
});

it('supports a direct link to the create tab and cancellation without saving', async () => {
  render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
  const form = await screen.findByRole('region', { name: 'Tạo đơn bán hàng' });
  fireEvent.click(within(form).getByRole('button', { name: 'Hủy' }));
  await waitFor(() => expect(screen.queryByRole('region', { name: 'Tạo đơn bán hàng' })).not.toBeInTheDocument());
  expect(createSalesOrder).not.toHaveBeenCalled();
});

it('shows totals for the selected phone and updates invoices after a bulk payment', async () => {
  const phone = '0912345678';
  const first = { id: '1', code: 'BH001', customer: 'Linh', phone, quantity: 1, totalWeight: 1, unitPrice: 30000, totalAmount: 30000, paidAmount: 0, status: 'DEBT' };
  const second = { ...first, id: '2', code: 'BH002', customer: 'Thùy Linh', unitPrice: 40000, totalAmount: 40000, paidAmount: 10000, status: 'PARTIAL' };
  listSalesCustomers.mockResolvedValueOnce([{ id: 2, name: 'Thùy Linh', phone }]);
  listSalesOrders.mockResolvedValueOnce([first, second, { ...first, id: '3', code: 'BH003', phone: '0901111111' }]);
  paySalesOrders.mockResolvedValueOnce([{ ...first, paidAmount: 30000, status: 'PAID' }]);
  render(<MemoryRouter initialEntries={['/sales?tab=customers']}><SalesView /></MemoryRouter>);
  fireEvent.click(await screen.findByRole('button', { name: 'Xem hóa đơn của Thùy Linh' }));
  const pay = await screen.findByRole('button', { name: 'Thanh toán', exact: true });
  expect(screen.getByText('70.000 đ')).toBeInTheDocument();
  expect(screen.getByText('10.000 đ')).toBeInTheDocument();
  expect(screen.getByText('60.000 đ')).toBeInTheDocument();
  expect(screen.queryByText('BH003')).not.toBeInTheDocument();
  fireEvent.click(pay);
  const dialog = screen.getByRole('dialog', { name: 'Thanh toán công nợ' });
  fireEvent.change(within(dialog).getByLabelText('Hình thức thanh toán'), { target: { value: 'Chuyển khoản' } });
  fireEvent.change(within(dialog).getByLabelText('Số tiền thanh toán (đ)'), { target: { value: '30000' } });
  expect(within(dialog).getByLabelText('Số tiền thanh toán (đ)')).toHaveValue('30.000');
  fireEvent.click(within(dialog).getByRole('button', { name: 'Xác nhận thanh toán' }));
  await waitFor(() => expect(dialog).not.toBeInTheDocument());
  expect(paySalesOrders).toHaveBeenCalledWith({ phone, amount: 30000, expectedDebt: 60000, paymentMethod: 'Chuyển khoản' });
  expect(screen.getAllByText('Đã thanh toán')).toHaveLength(2);
  expect(screen.getAllByText('30.000 đ').some(node => node.parentElement.textContent.includes('Còn nợ'))).toBe(true);
});

const ocrData = { isWeightSlip: true, customer: 'OCR Buyer', phone: '0912345678', address: 'Ha Noi', date: '2026-10-30',
  areaName: 'Khu A', barnName: 'Chuồng A', cycleCode: 'L000002', quantity: 100, maleQuantity: 100, femaleQuantity: 0,
  totalWeight: 250, unitPrice: 60000, warnings: [], weighings: [] };

const groupedSlip = { ...ocrData, quantity: 600, totalWeight: 1080, maleQuantity: 300, femaleQuantity: 300, unitPrice: 78000,
  weighings: [185, 190, 185, 175, 175, 170].map((weight, index) => ({ code: String(index + 1),
    quantity: 100, netWeight: weight, maleQuantity: index < 3 ? 100 : 0, femaleQuantity: index < 3 ? 0 : 100 })) };
it('reviews OCR in a purchase-style draft dialog with two gender lines and no duplicated sex inputs', async () => {
  extractWeightSlip.mockResolvedValue({ ...groupedSlip, reviewFields: ['maleQuantity', 'femaleQuantity', 'weighings'] });
  getCycle.mockResolvedValue({ metrics: { currentQuantity: 1900 }, flocks: multiFlocks });
  confirmWeightSlip.mockImplementation(async body => ({ ...body, code: 'BH-OCR-LINES', totalAmount: 84240000 }));
  await uploadSlip();
  const dialog = await screen.findByRole('dialog', { name: 'Đối chiếu phiếu cân & Tạo đơn bán hàng' });
  await within(dialog).findByDisplayValue('OCR Buyer');
  expect(dialog).toHaveTextContent('chỉ là bản nháp');
  const first = within(within(dialog).getByRole('group', { name: 'Dòng xuất bán 1' }));
  const second = within(within(dialog).getByRole('group', { name: 'Dòng xuất bán 2' }));
  expect(first.getByLabelText('Đàn xuất bán')).toHaveValue('gender:MALE');
  expect(first.getByPlaceholderText('VD: 1000')).toHaveValue(300);
  expect(first.getByPlaceholderText('VD: 2150')).toHaveValue(560);
  expect(second.getByLabelText('Đàn xuất bán')).toHaveValue('gender:FEMALE');
  expect(second.getByPlaceholderText('VD: 1000')).toHaveValue(300);
  expect(second.getByPlaceholderText('VD: 2150')).toHaveValue(520);
  expect(screen.queryByLabelText('Số con trống')).not.toBeInTheDocument();
  const originalRows = screen.getByText('Chi tiết lượt cân gốc (6 lượt)').closest('details');
  expect(originalRows).not.toHaveAttribute('open');
  fireEvent.click(dialog.parentElement);
  expect(dialog).toBeInTheDocument();
  expect(confirmWeightSlip).not.toHaveBeenCalled();
  fireEvent.click(within(dialog).getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await waitFor(() => expect(confirmWeightSlip).toHaveBeenCalledWith(expect.objectContaining({ quantity: 600, totalWeight: 1080,
    items: [expect.objectContaining({ flockId: null, gender: 'MALE', quantity: 300, totalWeight: 560, maleQuantity: 300, femaleQuantity: 0 }),
      expect.objectContaining({ flockId: null, gender: 'FEMALE', quantity: 300, totalWeight: 520, maleQuantity: 0, femaleQuantity: 300 })] }), expect.any(File)));
});
it('edits a proven single-sex OCR line without leaving stale hidden headcounts', async () => {
  extractWeightSlip.mockResolvedValue(groupedSlip);
  getCycle.mockResolvedValue({ metrics: { currentQuantity: 1900 }, flocks: multiFlocks });
  confirmWeightSlip.mockImplementation(async body => ({ ...body, code: 'BH-OCR-EDIT', totalAmount: 84240000 }));
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  const first = within(screen.getByRole('group', { name: 'Dòng xuất bán 1' }));
  fireEvent.change(first.getByPlaceholderText('VD: 1000'), { target: { value: '250' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await waitFor(() => expect(confirmWeightSlip).toHaveBeenCalledWith(expect.objectContaining({ quantity: 550,
    maleQuantity: 250, femaleQuantity: 300, items: [expect.objectContaining({ quantity: 250, maleQuantity: 250, femaleQuantity: 0 }), expect.anything()] }), expect.any(File)));
});
it('replaces extracted lines when another slip is selected', async () => {
  extractWeightSlip.mockResolvedValueOnce(groupedSlip).mockResolvedValueOnce({ ...ocrData, customer: 'Phiếu thay thế' });
  getCycle.mockResolvedValue({ metrics: { currentQuantity: 1900 }, flocks: multiFlocks });
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  expect(screen.getByRole('group', { name: 'Dòng xuất bán 2' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Chọn phiếu khác' }));
  const capture = screen.getByRole('dialog', { name: 'Bóc tách phiếu cân' });
  fireEvent.change(within(capture).getByLabelText('Tải ảnh hoặc PDF phiếu cân'), { target: { files: [new File(['new'], 'phieu-moi.png', { type: 'image/png' })] } });
  await screen.findByDisplayValue('Phiếu thay thế');
  expect(screen.queryByRole('group', { name: 'Dòng xuất bán 2' })).not.toBeInTheDocument();
  expect(screen.getByPlaceholderText('VD: 1000')).toHaveValue(100);
  expect(screen.queryByLabelText('Số con trống')).not.toBeInTheDocument();
});

it('reviews the seven-column slip and submits corrected male/female counts', async () => {
  extractWeightSlip.mockResolvedValue({ ...ocrData, hasGenderColumns: true, maleQuantity: 40, femaleQuantity: 60,
    totalWeight: 200, totalGrossWeight: 210, totalTareWeight: 10, totalCages: 4,
    weighings: [{ code: '1', tareWeight: 10, cages: 4, grossWeight: 210, netWeight: 200, quantity: 100, maleQuantity: 40, femaleQuantity: 60 }] });
  confirmWeightSlip.mockImplementation(async body => ({ ...body, code: 'BH-GENDER', totalAmount: body.totalWeight * body.unitPrice }));
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  const review = screen.getByRole('region', { name: 'Chi tiết lượt cân OCR' });
  expect(within(review).getAllByRole('columnheader').map(header => header.textContent))
    .toEqual(['Mã cân / Bì (kg)', 'Số lồng', 'Cân cả lồng (kg)', 'Cân thực tế (kg)', 'Số con', 'Trống', 'Mái']);
  expect(screen.queryByLabelText('Số con trống')).not.toBeInTheDocument();
  expect(screen.queryByLabelText('Số con mái')).not.toBeInTheDocument();
  const first = within(screen.getByRole('group', { name: 'Dòng xuất bán 1' }));
  const second = within(screen.getByRole('group', { name: 'Dòng xuất bán 2' }));
  expect(first.getByPlaceholderText('VD: 2150')).toHaveValue(null);
  fireEvent.change(first.getByPlaceholderText('VD: 1000'), { target: { value: '50' } });
  fireEvent.change(second.getByPlaceholderText('VD: 1000'), { target: { value: '50' } });
  fireEvent.change(first.getByPlaceholderText('VD: 2150'), { target: { value: '100' } });
  fireEvent.change(second.getByPlaceholderText('VD: 2150'), { target: { value: '100' } });
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await waitFor(() => expect(confirmWeightSlip).toHaveBeenCalledWith(expect.objectContaining({ cycleId: 2, flockId: null,
    maleQuantity: 50, femaleQuantity: 50, quantity: 100, totalWeight: 200 }), expect.any(File)));
  await screen.findByText('BH-GENDER');
});

it('blocks unclear sex counts until a specific mixed flock is explicitly selected', async () => {
  extractWeightSlip.mockResolvedValue({ ...ocrData, hasGenderColumns: true, maleQuantity: null, femaleQuantity: null });
  getCycle.mockResolvedValue({ metrics: { currentQuantity: 3000 }, flocks: [
    { id: 13, code: 'H0013', name: 'MÍA XÔ', quantity: 546, status: 'ACTIVE', gender: 'MIXED' },
  ] });
  confirmWeightSlip.mockImplementation(async body => ({ ...body, code: 'BH-MIXED', totalAmount: body.totalWeight * body.unitPrice }));
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Chưa xác định đủ số trống/mái');
  expect(confirmWeightSlip).not.toHaveBeenCalled();
  fireEvent.change(screen.getByLabelText('Đàn xuất bán'), { target: { value: 'gender:MIXED' } });
  fireEvent.change(screen.getByPlaceholderText('VD: 1000'), { target: { value: '100' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await waitFor(() => expect(confirmWeightSlip).toHaveBeenCalledWith(expect.objectContaining({ flockId: null, items: [expect.objectContaining({ gender: 'MIXED' })],
    maleQuantity: null, femaleQuantity: null }), expect.any(File)));
  await screen.findByText('BH-MIXED');
});

it('leaves the cycle empty when the OCR barn has more than one matching cycle', async () => {
  listCycles.mockResolvedValue([{ id: 2, code: 'L000002' }, { id: 3, code: 'L000003' }]);
  extractWeightSlip.mockResolvedValue({ ...ocrData, cycleCode: null });
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  const select = screen.getByRole('option', { name: 'Chọn khu nuôi - chuồng - lứa' }).closest('select');
  expect(select).toHaveValue('');
  expect(confirmWeightSlip).not.toHaveBeenCalled();
});

it('does not silently replace OCR gender counts when the user changes the selected flock and total', async () => {
  extractWeightSlip.mockResolvedValue({ ...ocrData, maleQuantity: 40, femaleQuantity: 60 });
  getCycle.mockResolvedValue({ metrics: { currentQuantity: 1000 }, flocks: [
    { id: 12, code: 'H0012', name: 'MÍA MÁI', quantity: 1000, status: 'ACTIVE', gender: 'FEMALE' },
  ] });
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  const first = within(screen.getByRole('group', { name: 'Dòng xuất bán 1' }));
  const second = within(screen.getByRole('group', { name: 'Dòng xuất bán 2' }));
  await first.findByRole('option', { name: /Cả lứa · Mái/ });
  fireEvent.change(first.getByLabelText('Đàn xuất bán'), { target: { value: 'gender:FEMALE' } });
  fireEvent.change(first.getByPlaceholderText('VD: 1000'), { target: { value: '100' } });
  fireEvent.change(first.getByPlaceholderText('VD: 2150'), { target: { value: '100' } });
  fireEvent.change(second.getByPlaceholderText('VD: 2150'), { target: { value: '150' } });
  expect(screen.queryByLabelText('Số con trống')).not.toBeInTheDocument();
  expect(second.getByPlaceholderText('VD: 1000')).toHaveValue(60);
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('không phù hợp với đàn đã chọn');
  expect(confirmWeightSlip).not.toHaveBeenCalled();
});
async function uploadSlip() {
  render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
  const button = await screen.findByRole('button', { name: 'Bóc tách phiếu cân' });
  await waitFor(() => expect(button).toBeEnabled());
  fireEvent.click(button);
  const dialog = screen.getByRole('dialog', { name: 'Bóc tách phiếu cân' });
  const file = new File(['image'], 'phieu-can.png', { type: 'image/png' });
  fireEvent.change(within(dialog).getByLabelText('Tải ảnh hoặc PDF phiếu cân'), { target: { files: [file] } });
  return file;
}
it('reviews OCR beside the original, allows edits and confirms the document with the order', async () => {
  extractWeightSlip.mockResolvedValue(ocrData);
  confirmWeightSlip.mockImplementation(async body => ({ ...body, code: 'BH-OCR', totalAmount: body.totalWeight * body.unitPrice, weightSlipUrl: '/weigh-slips/test.png' }));
  const file = await uploadSlip();
  const buyer = await screen.findByDisplayValue('OCR Buyer');
  expect(screen.getByAltText('Ảnh phiếu cân gốc')).toHaveAttribute('src', 'blob:weight-slip');
  expect(createSalesOrder).not.toHaveBeenCalled();
  expect(confirmWeightSlip).not.toHaveBeenCalled();
  fireEvent.change(buyer, { target: { value: 'Buyer corrected' } });
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await waitFor(() => expect(confirmWeightSlip).toHaveBeenCalledWith(expect.objectContaining({ customer: 'Buyer corrected',
    quantity: 100, totalWeight: 250, unitPrice: 60000, status: 'DEBT', flock: 'Khu A - Chuồng A - L000002' }), file));
  await screen.findByText('BH-OCR');
  expect(screen.getByRole('link', { name: 'Xem phiếu cân BH-OCR' })).toHaveAttribute('href', '/weigh-slips/test.png');
});
it('keeps the editable OCR draft after a save failure and retries with the same order ID', async () => {
  extractWeightSlip.mockResolvedValue(ocrData);
  confirmWeightSlip.mockRejectedValueOnce(new Error('offline')).mockImplementation(async body => ({ ...body, code: 'BH-RETRY', totalAmount: body.totalWeight * body.unitPrice }));
  await uploadSlip(); await screen.findByDisplayValue('OCR Buyer');
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await screen.findByRole('alert');
  expect(screen.getByDisplayValue('OCR Buyer')).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  await screen.findByText('BH-RETRY');
  expect(confirmWeightSlip.mock.calls.at(-1)[0].id).toBe(confirmWeightSlip.mock.calls.at(-2)[0].id);
});
it('does not save when OCR fails', async () => {
  extractWeightSlip.mockRejectedValueOnce(new Error('OCR unavailable'));
  await uploadSlip();
  expect(await screen.findByRole('alert')).toHaveTextContent('Không bóc tách được phiếu cân. Vui lòng thử lại.');
  expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeDisabled();
  expect(confirmWeightSlip).not.toHaveBeenCalled();
});
it('shows handwriting review warnings and leaves an uncertain OCR date empty', async () => {
  extractWeightSlip.mockResolvedValue({ ...ocrData, date: null, reviewFields: ['date', 'quantity'],
    warnings: ['Ngày cân: các lần đọc chữ viết tay chưa thống nhất.'] });
  await uploadSlip();
  await screen.findByDisplayValue('OCR Buyer');
  expect(screen.getByRole('status', { name: 'Đối chiếu dữ liệu OCR' })).toHaveTextContent('Ngày cân: các lần đọc chữ viết tay chưa thống nhất.');
  const date = screen.getByLabelText(/Ngày xuất chuồng/);
  expect(date).toHaveValue('');
  expect(date).toBeInvalid();
  expect(date.closest('.farmshift-form-group').className).toContain('ocrNeedsReview');
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận và lưu đơn bán' }));
  expect(confirmWeightSlip).not.toHaveBeenCalled();
});
it('offers file upload when camera access is denied', async () => {
  const previous = Object.getOwnPropertyDescriptor(navigator, 'mediaDevices');
  Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: { getUserMedia: vi.fn().mockRejectedValue(new Error('denied')) } });
  try {
    render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
    const button = await screen.findByRole('button', { name: 'Bóc tách phiếu cân' });
    await waitFor(() => expect(button).toBeEnabled()); fireEvent.click(button);
    fireEvent.click(screen.getByRole('tab', { name: 'Chụp ảnh trực tiếp' }));
    fireEvent.click(screen.getByRole('button', { name: 'Bật camera' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Không mở được camera');
    expect(screen.getByRole('tab', { name: 'Tải file / Kéo thả' })).toBeEnabled();
  } finally {
    if (previous) Object.defineProperty(navigator, 'mediaDevices', previous); else delete navigator.mediaDevices;
  }
});

it('resolves headcount from BarnDto.currentQuantity for cycle option label and Tất cả quick button', async () => {
  listBarns.mockResolvedValueOnce([
    { id: 2, name: 'Chuồng Trống', areaName: 'Khu A', currentQuantity: 0 },
    { id: 1, name: 'Chuồng A1', areaName: 'Khu A', currentQuantity: 1500, activeCycleCode: 'L000010' },
  ]);
  listCycles.mockImplementation(async (barnId) => (
    barnId === 1 ? [{ id: 20, code: 'L000010', cycleNumber: 1 }] : []
  ));
  render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
  const option = await screen.findByRole('option', { name: 'Khu A - Chuồng A1 - L000010 (Còn 1.500 con)' });
  expect(option).toBeInTheDocument();
  const select = option.closest('select');
  fireEvent.change(select, { target: { value: '20' } });
  const maxBtn = await screen.findByRole('button', { name: 'Tất cả' });
  fireEvent.click(maxBtn);
  expect(screen.getByPlaceholderText('VD: 1000')).toHaveValue(1500);
});


it('selects a flock, fills its stock and saves manually without a weight slip', async () => {
  getCycle.mockResolvedValueOnce({ metrics: { currentQuantity: 3000 }, flocks: [
    { id: 11, code: 'H0011', name: 'MIA TRONG', quantity: 1223, status: 'ACTIVE', gender: 'MALE' },
    { id: 12, code: 'H0012', name: 'MIA MAI', quantity: 1231, status: 'ACTIVE', gender: 'FEMALE' },
    { id: 13, code: 'H0013', name: 'MIA XO', quantity: 546, status: 'ACTIVE', gender: 'MIXED' },
  ] });
  render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
  const form = await screen.findByRole('region', { name: 'Tạo đơn bán hàng' });
  await within(form).findByRole('option', { name: 'Khu A - Chuồng A - L000002' });
  fireEvent.change(within(form).getAllByRole('combobox')[0], { target: { value: '2' } });
  await screen.findByRole('option', { name: /^Mái \(Còn/ });
  expect(within(form).queryByRole('button', { name: 'Tất cả' })).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Đàn xuất bán'), { target: { value: 'gender:FEMALE' } });
  fireEvent.click(within(form).getByRole('button', { name: 'Tất cả' }));
  expect(within(form).getByPlaceholderText('VD: 1000')).toHaveValue(1231);
  fireEvent.change(within(form).getAllByRole('textbox')[0], { target: { value: 'Khách bắt lẻ' } });
  fireEvent.change(within(form).getByLabelText(/Số điện thoại/), { target: { value: '0912345678' } });
  fireEvent.change(within(form).getByLabelText(/Địa chỉ/), { target: { value: 'Hà Nội' } });
  fireEvent.change(within(form).getByPlaceholderText('VD: 2150'), { target: { value: '2462' } });
  fireEvent.change(within(form).getByPlaceholderText('VD: 78.000'), { target: { value: '50000' } });
  await waitFor(() => expect(within(form).getByRole('button', { name: 'Lưu đơn bán' })).toBeEnabled());
  fireEvent.click(within(form).getByRole('button', { name: 'Lưu đơn bán' }));
  await waitFor(() => expect(createSalesOrder).toHaveBeenCalledWith(expect.objectContaining({ cycleId: 2, flockId: null, items: [expect.objectContaining({ gender: 'FEMALE' })],
    quantity: 1231, totalWeight: 2462, unitPrice: 50000 })));
  expect(confirmWeightSlip).not.toHaveBeenCalled();
});

it('combines multiple male flocks into one clearly labelled stock choice', async () => {
  await openMultiLineSale([...multiFlocks, { id: 14, code: 'H0014', name: 'Đàn bổ sung', gender: 'MALE', quantity: 100, status: 'ACTIVE' }]);
  const select=screen.getByLabelText('Đàn xuất bán');
  expect(within(select).getByRole('option', { name: 'Trống (Còn 523 con)' })).toBeInTheDocument();
  expect(within(select).getByRole('option', { name: 'Mái (Còn 931 con)' })).toBeInTheDocument();
  expect(within(select).queryByRole('option', { name: /Cả lứa/ })).not.toBeInTheDocument();
  fillSalesLine(1, 'gender:MALE', 1, 1046, 60000);
  fireEvent.click(screen.getByRole('button', { name: 'Tất cả' }));
  expect(screen.getByPlaceholderText('VD: 1000')).toHaveValue(523);
  fireEvent.click(screen.getByRole('button', { name: 'Lưu đơn bán' }));
  await waitFor(()=>expect(createSalesOrder).toHaveBeenCalledWith(expect.objectContaining({
    items:[expect.objectContaining({flockId:null,gender:'MALE',quantity:523})],
  })));
});

it.each([['MALE','Trống'],['FEMALE','Mái'],['MIXED','Xô']])('allows the entire cycle when only %s stock remains', async (gender,label) => {
  getCycle.mockResolvedValue({metrics:{currentQuantity:500},flocks:[
    {id:11,gender,quantity:400,status:'ACTIVE'}, {id:12,gender,quantity:100,status:'ACTIVE'},
  ]});
  render(<MemoryRouter initialEntries={['/sales?tab=create']}><SalesView /></MemoryRouter>);
  const option=await screen.findByRole('option',{name:'Khu A - Chuồng A - L000002'});
  fireEvent.change(option.closest('select'),{target:{value:'2'}});
  expect(await screen.findByRole('option',{name:`Cả lứa · ${label} (Còn 500 con)`})).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button',{name:'Tất cả'}));
  expect(screen.getByPlaceholderText('VD: 1000')).toHaveValue(500);
});

it('restores grouped quantities including depleted flocks when editing', async () => {
  const saved={id:'group-edit',code:'BH-GROUP-EDIT',customer:'Khách sửa nhóm',phone:'0912345678',address:'Hà Nội',
    date:'2026-11-29',flock:'Khu A - Chuồng A - L000002',cycleId:2,quantity:500,totalWeight:1000,unitPrice:60000,totalAmount:60000000,paidAmount:60000000,
    items:[{flockId:null,gender:'MALE',quantity:500,totalWeight:1000,unitPrice:60000,maleQuantity:500,femaleQuantity:0}]};
  listSalesOrders.mockResolvedValueOnce([saved]);
  getCycle.mockResolvedValue({metrics:{currentQuantity:203},flocks:[
    {id:11,name:'Trống cũ',gender:'MALE',quantity:0,status:'ARCHIVED'},
    {id:14,name:'Trống mới',gender:'MALE',quantity:123,status:'ACTIVE'},
    {id:12,name:'Mái',gender:'FEMALE',quantity:80,status:'ACTIVE'},
  ]});
  updateSalesOrder.mockImplementation(async (_id,body)=>({...body,code:saved.code}));
  render(<MemoryRouter initialEntries={['/sales?tab=orders']}><SalesView /></MemoryRouter>);
  fireEvent.click(await screen.findByRole('button',{name:`Sửa hóa đơn ${saved.code}`}));
  const dialog=await screen.findByRole('dialog');
  await waitFor(() => expect(within(dialog).getByLabelText('Đàn xuất bán')).toHaveValue('Trống'));
  expect(within(dialog).getByLabelText('Đàn xuất bán')).toHaveAttribute('readonly');
  expect(within(dialog).queryByRole('button',{name:'Tất cả'})).not.toBeInTheDocument();
  expect(within(dialog).queryByRole('button',{name:'Thêm dòng xuất bán'})).not.toBeInTheDocument();
  expect(within(dialog).queryByRole('button',{name:/Xóa dòng xuất bán/})).not.toBeInTheDocument();
  expect(within(dialog).getByPlaceholderText('VD: 1000')).toHaveValue(500);
  fireEvent.change(within(dialog).getByPlaceholderText('VD: 1000'), {target:{value:'623'}});
  expect(within(dialog).getByPlaceholderText('VD: 1000')).toHaveValue(623);
  fireEvent.click(within(dialog).getByRole('button',{name:'Lưu thay đổi'}));
  await waitFor(()=>expect(updateSalesOrder).toHaveBeenCalledWith(saved.id,expect.objectContaining({
    items:[expect.objectContaining({flockId:null,gender:'MALE',quantity:623})],
  })));
});
