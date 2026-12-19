import React from 'react';
import { afterAll, beforeAll, beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { BreedingSettingsView } from '../features/farmshift/BreedingSettingsView';
import * as service from '../services/farmingProgramService';

vi.mock('../features/farmshift/FarmingProgramsPanel', () => ({ FarmingProgramsPanel: () => <div>Chương trình nuôi</div> }));
vi.mock('../layouts/FarmShiftLayout', () => ({ FarmShiftLayout: ({ actions, children }) => <main>{actions}{children}</main> }));
vi.mock('../context/NotificationContext', () => ({ useNotification: () => ({ showToast: vi.fn() }) }));
vi.mock('../services/farmingProgramService', () => ({ listPrograms: vi.fn(), exportProgramExcel: vi.fn(), exportProgramsExcel: vi.fn() }));
const rows = [{ id: 1, code: 'CT0001', name: 'Gà Hồ' }, { id: 2, code: 'CT0002', name: 'Gà Mía' }];
const originalShow = HTMLDialogElement.prototype.showModal;
const originalClose = HTMLDialogElement.prototype.close;
beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
});
afterAll(() => {
  HTMLDialogElement.prototype.showModal = originalShow;
  HTMLDialogElement.prototype.close = originalClose;
});
beforeEach(() => {
  vi.restoreAllMocks();
  vi.clearAllMocks();
  service.listPrograms.mockResolvedValue(rows);
  service.exportProgramExcel.mockResolvedValue(new Blob(['xlsx']));
  service.exportProgramsExcel.mockResolvedValue(new Blob(['zip']));
  URL.createObjectURL = vi.fn(() => 'blob:program-export');
  URL.revokeObjectURL = vi.fn();
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
});
const open = async () => {
  render(<MemoryRouter><BreedingSettingsView /></MemoryRouter>);
  fireEvent.click(screen.getByRole('button', { name: 'Xuất Excel' }));
  await screen.findByLabelText('Tất cả chương trình (2)');
};
it('connects the page export button and exports all programs as a ZIP', async () => {
  await open();
  fireEvent.click(screen.getByRole('button', { name: 'Xuất 2 chương trình' }));
  await waitFor(() => expect(service.exportProgramsExcel).toHaveBeenCalledWith([1, 2]));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
});
it('exports only a specifically selected program as XLSX and rejects empty selection', async () => {
  await open();
  fireEvent.click(screen.getByLabelText('Chọn chương trình cụ thể'));
  expect(screen.getByRole('button', { name: 'Xuất 0 chương trình' })).toBeDisabled();
  fireEvent.click(screen.getByLabelText('Gà Mía · CT0002'));
  fireEvent.click(screen.getByRole('button', { name: 'Xuất 1 chương trình' }));
  await waitFor(() => expect(service.exportProgramExcel).toHaveBeenCalledWith(2));
  expect(service.exportProgramsExcel).not.toHaveBeenCalled();
});
it('keeps selected programs after a download failure so the user can retry', async () => {
  service.exportProgramsExcel.mockRejectedValueOnce(new Error('Không tải được file.'));
  await open();
  fireEvent.click(screen.getByRole('button', { name: 'Xuất 2 chương trình' }));
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  expect(screen.getByRole('dialog')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Xuất 2 chương trình' }));
  await waitFor(() => expect(service.exportProgramsExcel).toHaveBeenCalledTimes(2));
});
it('handles an empty program list without downloading', async () => {
  service.listPrograms.mockResolvedValueOnce([]);
  render(<MemoryRouter><BreedingSettingsView /></MemoryRouter>);
  fireEvent.click(screen.getByRole('button', { name: 'Xuất Excel' }));
  expect(await screen.findByText('Chưa có chương trình nuôi để xuất.')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Xuất 0 chương trình' })).toBeDisabled();
});
