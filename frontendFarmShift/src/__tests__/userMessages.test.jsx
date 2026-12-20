import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { render, screen, fireEvent, cleanup } from '@testing-library/react';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
import { cwd } from 'node:process';
import { resolve } from 'node:path';
import { stripMessageCodes, toUserMessage, normalizeApiError, normalizeResponseMessages } from '../utils/userMessages';
import { api } from '../utils/api';
import { installVietnameseValidation } from '../utils/vietnameseValidation';
import { NotificationProvider, useNotification } from '../context/NotificationContext';
import { AppErrorBoundary } from '../components/AppErrorBoundary';

describe('public Vietnamese messages', () => {
  it('preserves Excel error locations through success and error response normalization', async () => {
    const cell = { sheet: 'CamDinhMuc', row: 2, column: 'DenNgay', message: 'Ngày kết thúc không hợp lệ (MSG07).' };
    const response = { message: 'Dữ liệu không hợp lệ.', data: { valid: false, errors: [cell] } };
    expect(normalizeResponseMessages(response).data.errors[0]).toEqual({ ...cell, message: 'Ngày kết thúc không hợp lệ.' });
    const error = normalizeApiError({ response: { status: 422, data: response } });
    expect(error.response.data.data.errors[0]).toEqual({ ...cell, message: 'Ngày kết thúc không hợp lệ.' });
    await expect(api.post('/farming-programs/import-excel', {}, { adapter: async config => {
      throw Object.assign(new Error('Request failed with status code 422'), { config, response: { status: 422, data: response } });
    } })).rejects.toMatchObject({ response: { data: { data: { errors: [{ sheet: 'CamDinhMuc', column: 'DenNgay', row: 2 }] } } } });
  });
  it.each([
    ['Vượt tồn (MSG27).', 'Vượt tồn.'],
    ['Vượt tồn [MSG 27].', 'Vượt tồn.'],
    ['MSG30: Dữ liệu chỉ là bản nháp.', 'Dữ liệu chỉ là bản nháp.'],
    ['Không có quyền (MSG05 / MSG60).', 'Không có quyền.'],
    ['Không có quyền (mã lỗi: MSG05).', 'Không có quyền.'],
    ['Xuất (3000) vượt tồn (1223 con) (MSG27).', 'Xuất (3000) vượt tồn (1223 con).'],
  ])('removes markers without removing ordinary business parentheses: %s', (input, expected) => {
    expect(stripMessageCodes(input)).toBe(expected);
  });

  it('resolves a bare system code but keeps detailed Vietnamese messages', () => {
    expect(toUserMessage('MSG27')).toMatch(/Tồn kho/);
    expect(toUserMessage('Xuất (3000) vượt tồn (1223 con) (MSG27).')).toBe('Xuất (3000) vượt tồn (1223 con).');
    expect(toUserMessage('Unknown provider diagnostic')).toBe('Không thể thực hiện thao tác. Vui lòng thử lại.');
    expect(toUserMessage('Changes saved successfully.')).toBe('Đã lưu các thay đổi thành công.');
  });

  it('normalizes nested warnings while preserving business data, metadata and signed actions', () => {
    const pendingAction = { title: 'MSG60', payload: { message: 'Keep exact bytes MSG27' }, actionToken: 'signature' };
    const result = normalizeResponseMessages({ message: 'Đã lưu (MSG03).', errorCode: 'MSG27', messageCode: 'MSG30',
      data: { customer: 'English Customer MSG27', note: 'User note (MSG27)', warnings: ['Cần kiểm tra (MSG55).'],
        pendingAction, detail: [{ type: 'value_error', loc: ['body', 'name'], msg: 'Validation failed' }] } });
    expect(result.message).toBe('Đã lưu.');
    expect(result.errorCode).toBe('MSG27'); expect(result.messageCode).toBe('MSG30');
    expect(result.data.customer).toBe('English Customer MSG27'); expect(result.data.note).toBe('User note (MSG27)');
    expect(result.data.pendingAction).toBe(pendingAction);
    expect(result.data.warnings).toEqual(['Cần kiểm tra.']);
    expect(result.data.detail[0]).toMatchObject({ type: 'value_error', loc: ['body', 'name'] });
    expect(result.data.detail[0].msg).toMatch(/Dữ liệu không hợp lệ/);
  });

  it.each([
    ['Network Error', 'ERR_NETWORK', /Không thể kết nối/],
    ['timeout of 30000ms exceeded', 'ECONNABORTED', /quá thời gian chờ/],
    ['Permission denied', undefined, /Quyền truy cập/],
  ])('localizes transport and browser failures: %s', (message, code, expected) => {
    const error = Object.assign(new Error(message), { code });
    expect(normalizeApiError(error).message).toMatch(expected);
    expect(error.code).toBe(code);
  });

  it('uses Vietnamese for gateway HTML and localizes field errors while retaining internal codes', () => {
    const html = Object.assign(new Error('Request failed with status code 502'), { response: { status: 502, data: '<html>Bad Gateway</html>' } });
    expect(normalizeApiError(html).response.data.message).toMatch(/Không thể/);
    const error = { response: { status: 400, data: { success: false, message: 'Dữ liệu không hợp lệ (MSG07).', errorCode: 'MSG07', data: { phone: 'Số điện thoại không hợp lệ (MSG07).' } } } };
    expect(normalizeApiError(error).response.data).toEqual({ success: false, message: 'Dữ liệu không hợp lệ.', errorCode: 'MSG07', data: { phone: 'Số điện thoại không hợp lệ.' } });
    const canceled = Object.assign(new Error('canceled'), { code: 'ERR_CANCELED' });
    expect(normalizeApiError(canceled).message).toBe('canceled');
  });

  it('applies normalization through the actual Axios response interceptor', async () => {
    const response = await api.post('/message-test', {}, { adapter: async config => ({ config, status: 200, data: { message: 'Đã lưu (MSG03).', data: { warnings: ['Kiểm tra [MSG55].'] } }, headers: {} }) });
    expect(response.data.message).toBe('Đã lưu.');
    expect(response.data.data.warnings).toEqual(['Kiểm tra.']);
    await expect(api.post('/message-test', {}, { adapter: async config => {
      throw Object.assign(new Error('Network Error'), { config, code: 'ERR_NETWORK' });
    } })).rejects.toThrow(/Không thể kết nối máy chủ/);
  });

  it('localizes native HTML validation and clears its own error after input', () => {
    const remove = installVietnameseValidation();
    try {
      render(<input aria-label="Email kiểm tra" type="email" required />);
      const input = screen.getByLabelText('Email kiểm tra');
      expect(input.checkValidity()).toBe(false);
      expect(input.validationMessage).toBe('Vui lòng điền thông tin bắt buộc.');
      fireEvent.input(input, { target: { value: 'wrong' } });
      expect(input.checkValidity()).toBe(false);
      expect(input.validationMessage).toBe('Vui lòng nhập địa chỉ email hợp lệ.');
      fireEvent.input(input, { target: { value: 'valid@example.com' } });
      expect(input.checkValidity()).toBe(true);
    } finally { remove(); cleanup(); }
  });

  it('normalizes toasts and old notifications already persisted in localStorage', () => {
    localStorage.setItem('farmshift_alerts', JSON.stringify([{ id: 'old', value: 'Đã lưu (MSG03).', barn: 'Hệ thống', read: true }]));
    function Trigger() {
      const { alerts, activeToast, showToast } = useNotification();
      return <><span data-testid="history">{alerts[0]?.value}</span><span data-testid="toast">{activeToast?.value}</span>
        <button onClick={() => showToast('Lỗi tồn (MSG27).', 'error')}>Kiểm tra</button></>;
    }
    try {
      render(<NotificationProvider><Trigger /></NotificationProvider>);
      expect(screen.getByTestId('history')).toHaveTextContent('Đã lưu.');
      fireEvent.click(screen.getByText('Kiểm tra'));
      expect(screen.getByTestId('toast')).toHaveTextContent('Lỗi tồn.');
      expect(screen.getByTestId('toast')).not.toHaveTextContent('MSG');
    } finally { cleanup(); localStorage.clear(); }
  });

  it('sanitizes background push notifications even when the SPA is closed', async () => {
    const handlers = {};
    const showNotification = vi.fn(async () => {});
    const worker = { addEventListener: (name, handler) => { handlers[name] = handler; }, registration: { showNotification } };
    worker.importScripts = () => runInNewContext(readFileSync(resolve(cwd(), 'public/notificationMessages.js'), 'utf8'), { self: worker });
    runInNewContext(readFileSync(resolve(cwd(), 'public/sw.js'), 'utf8'), { self: worker });
    let pending;
    handlers.push({ data: { json: () => ({ title: 'Cảnh báo (MSG34)', body: 'Nhiệt độ cao (MSG34).' }) }, waitUntil: promise => { pending = promise; } });
    await pending;
    expect(showNotification).toHaveBeenCalledWith('Cảnh báo', expect.objectContaining({ body: 'Nhiệt độ cao.' }));
    handlers.push({ data: { json: () => ({ title: 'Internal Server Error', body: 'Unknown provider error' }) }, waitUntil: promise => { pending = promise; } });
    await pending;
    expect(showNotification).toHaveBeenLastCalledWith('FarmShift · Thông báo', expect.objectContaining({ body: 'Bạn có một thông báo mới từ hệ thống FarmShift.' }));
  });

  it('shows a Vietnamese recovery screen for an unexpected render failure', () => {
    const log = vi.spyOn(console, 'error').mockImplementation(() => {});
    function Broken() { throw new Error('Internal rendering error (MSG04)'); }
    try {
      render(<AppErrorBoundary><Broken /></AppErrorBoundary>);
      expect(screen.getByRole('alert')).toHaveTextContent('Không thể hiển thị trang');
      expect(screen.getByRole('alert')).not.toHaveTextContent('MSG');
      expect(screen.getByRole('button', { name: 'Tải lại trang' })).toBeInTheDocument();
    } finally { log.mockRestore(); }
  });
});
