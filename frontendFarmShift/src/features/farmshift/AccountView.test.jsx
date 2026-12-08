import React from 'react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, act, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AuthProvider } from '../../context/AuthContext';
import { NotificationProvider } from '../../context/NotificationContext';
import { AccountView, validateProfileField } from './AccountView';
import * as userService from '../../services/userService';
import * as employeeService from '../../services/employeeService';
import styles from './AccountView.module.css';

vi.mock('../../utils/api', () => ({
  api: {
    get: vi.fn(() => Promise.resolve({ data: { success: true, data: [] } })),
    post: vi.fn(() => Promise.resolve({ data: { success: true } })),
    put: vi.fn(() => Promise.resolve({ data: { success: true } })),
    delete: vi.fn(() => Promise.resolve({ data: { success: true } }))
  }
}));

describe('AccountView email validation and bidirectional profile/staff sync', () => {
  beforeEach(() => {
    sessionStorage.setItem('demo_mode', 'true');
  });

  afterEach(() => {
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  const openEmployeeEditor = async (overrides = {}) => {
    const employee = {
      id: 7, fullName: 'Lê Minh Tuấn', email: 'tuan@smartfarm.com', phone: '0966333447',
      roleName: 'ROLE_FARM_WORKER', isActive: true, ...overrides,
    };
    vi.spyOn(userService, 'getProfile').mockResolvedValue({
      fullName: 'Admin', email: 'admin@farmshift.local', role: 'ROLE_FARM_OWNER',
    });
    vi.spyOn(employeeService, 'getEmployees').mockResolvedValue([employee]);
    vi.spyOn(employeeService, 'getEmployeeSummary').mockResolvedValue({ total: 1, active: 1 });
    render(<MemoryRouter><AuthProvider><NotificationProvider><AccountView /></NotificationProvider></AuthProvider></MemoryRouter>);
    fireEvent.click(await screen.findByRole('button', { name: `Chỉnh sửa ${employee.fullName}` }));
    const form = screen.getByText('Chỉnh sửa & Phân quyền nhân viên').closest('.farmshift-modal').querySelector('form');
    return { employee, form, editor: within(form) };
  };

  it('validates employee fields while typing, clears repaired errors and only saves valid values', async () => {
    let completeSave;
    const update = vi.spyOn(employeeService, 'updateEmployee').mockImplementation(() => new Promise(resolve => { completeSave = resolve; }));
    const { employee, editor } = await openEmployeeEditor();
    expect(editor.queryByRole('alert')).not.toBeInTheDocument();

    for (const [label, invalid, valid, message] of [
      ['Họ và tên *', 'A', employee.fullName, 'ít nhất 2 ký tự'],
      ['Họ và tên *', 'A'.repeat(101), employee.fullName, '100 ký tự'],
      ['Email tài khoản *', 'sai-email', employee.email, 'không đúng định dạng'],
      ['Email tài khoản *', `${'a'.repeat(250)}@test.com`, employee.email, '255 ký tự'],
      ['Số điện thoại', '098abc', employee.phone, 'chỉ được chứa các chữ số'],
      ['Số điện thoại', '098', employee.phone, '10 hoặc 11 chữ số'],
      ['Số điện thoại', '1234567890', employee.phone, 'bắt đầu bằng số 0'],
    ]) {
      const input = editor.getByLabelText(label);
      fireEvent.change(input, { target: { value: invalid } });
      expect(editor.getByRole('alert')).toHaveTextContent(message);
      expect(input).toHaveAttribute('aria-invalid', 'true');
      expect(input).toHaveClass('is-invalid');
      fireEvent.click(editor.getByRole('button', { name: 'Lưu thay đổi' }));
      expect(update).not.toHaveBeenCalled();
      expect(input).toHaveFocus();
      fireEvent.change(input, { target: { value: valid } });
      expect(editor.queryByRole('alert')).not.toBeInTheDocument();
      expect(input).toHaveClass('is-valid');
    }
    expect(editor.getByText('10/11 số')).toBeInTheDocument();
    fireEvent.change(editor.getByLabelText('Số điện thoại'), { target: { value: '' } });
    expect(editor.queryByRole('alert')).not.toBeInTheDocument();
    fireEvent.click(editor.getByRole('button', { name: 'Lưu thay đổi' }));
    await waitFor(() => expect(update).toHaveBeenCalledWith(7, expect.objectContaining({
      fullName: employee.fullName, email: employee.email, phone: null,
    })));
    expect(editor.getByLabelText('Họ và tên *')).toBeDisabled();
    expect(editor.getByLabelText('Email tài khoản *')).toBeDisabled();
    expect(editor.getByLabelText('Số điện thoại')).toBeDisabled();
    await act(async () => completeSave(employee));
  });

  it('validates untouched employee fields on blur/submit and resets errors when the editor reopens', async () => {
    const update = vi.spyOn(employeeService, 'updateEmployee').mockResolvedValue({});
    const { employee, form, editor } = await openEmployeeEditor({ email: '', phone: '123' });
    expect(editor.queryByRole('alert')).not.toBeInTheDocument();
    fireEvent.blur(editor.getByLabelText('Số điện thoại'));
    expect(editor.getByRole('alert')).toHaveTextContent('10 hoặc 11 chữ số');
    fireEvent.submit(form);
    expect(editor.getAllByRole('alert')).toHaveLength(2);
    expect(editor.getByLabelText('Email tài khoản *')).toHaveFocus();
    expect(update).not.toHaveBeenCalled();
    fireEvent.click(editor.getByRole('button', { name: 'Hủy bỏ' }));
    fireEvent.click(screen.getByRole('button', { name: `Chỉnh sửa ${employee.fullName}` }));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Email tài khoản *')).toHaveAttribute('aria-invalid', 'false');
  });

  it('validateProfileField("email", ...) rejects malformed emails and accepts valid ones', () => {
    expect(validateProfileField('email', '')).toContain('bắt buộc');
    expect(validateProfileField('email', 'invalid-email')).toContain('không đúng định dạng');
    expect(validateProfileField('email', 'admin@localhost')).toContain('không đúng định dạng');
    expect(validateProfileField('email', 'hiepgacute1989@gmail.c')).toContain('không đúng định dạng');
    expect(validateProfileField('email', 'hiepgacute1989@gmail.com')).toBe('');
  });

  it('saving profile in Hồ sơ cá nhân triggers a refresh of getEmployees for Owner', async () => {
    vi.spyOn(userService, 'getProfile').mockResolvedValue({
      fullName: 'Admin',
      email: 'admin@farmshift.local',
      phone: '0988111222',
      citizenId: '001000000000',
      address: 'Vĩnh Phúc',
      dateOfBirth: '',
      role: 'ROLE_FARM_OWNER'
    });
    vi.spyOn(userService, 'updateProfile').mockResolvedValue({
      fullName: 'Admin',
      email: 'admin@farmshift.local',
      phone: '0966755098',
      citizenId: '001000000000',
      address: 'Vĩnh Phúc',
      dateOfBirth: '',
      role: 'ROLE_FARM_OWNER'
    });
    const getEmployeesSpy = vi.spyOn(employeeService, 'getEmployees').mockResolvedValue([
      {
        id: 1,
        fullName: 'Admin',
        email: 'admin@farmshift.local',
        phone: '0988111222',
        roleName: 'ROLE_FARM_OWNER',
        isActive: true
      }
    ]);
    vi.spyOn(employeeService, 'getEmployeeSummary').mockResolvedValue({
      total: 1, active: 1, inactive: 0, ownerCount: 1, accountantCount: 0, workerCount: 0
    });

    render(
      <MemoryRouter>
        <AuthProvider>
          <NotificationProvider>
            <AccountView />
          </NotificationProvider>
        </AuthProvider>
      </MemoryRouter>
    );

    const profileTabBtn = await screen.findByRole('button', { name: /Hồ sơ cá nhân/i });
    fireEvent.click(profileTabBtn);

    const phoneInput = await screen.findByLabelText(/Số điện thoại liên hệ/i);
    fireEvent.change(phoneInput, { target: { value: '0966755098' } });

    const initialCalls = getEmployeesSpy.mock.calls.length;

    const saveBtn = screen.getByRole('button', { name: /Lưu thay đổi hồ sơ/i });
    await act(async () => {
      fireEvent.click(saveBtn);
    });

    await waitFor(() => {
      expect(getEmployeesSpy.mock.calls.length).toBeGreaterThan(initialCalls);
    });
  });

  it('dims a disabled employee row and keeps the switch usable to reactivate it', async () => {
    let worker = { id: 7, fullName: 'Lê Minh Tuấn', email: 'tuan@smartfarm.com', phone: '0966333447', roleName: 'ROLE_FARM_WORKER', isActive: true };
    const owner = { id: 1, fullName: 'Admin', email: 'admin@farmshift.local', roleName: 'ROLE_FARM_OWNER', isActive: true };
    vi.spyOn(userService, 'getProfile').mockResolvedValue({ ...owner, role: 'ROLE_FARM_OWNER' });
    const getEmployees = vi.spyOn(employeeService, 'getEmployees').mockImplementation(async () => [owner, worker]);
    const update = vi.spyOn(employeeService, 'updateEmployee').mockImplementation(async (_, values) => {
      worker = { ...worker, ...values };
      return worker;
    });
    render(<MemoryRouter><AuthProvider><NotificationProvider><AccountView /></NotificationProvider></AuthProvider></MemoryRouter>);
    const toggle = await screen.findByRole('switch', { name: 'Trạng thái Lê Minh Tuấn' });
    expect(toggle).toBeChecked();
    expect(screen.getByRole('switch', { name: 'Trạng thái Admin' })).toBeDisabled();
    const listCalls = getEmployees.mock.calls.length;
    fireEvent.click(toggle);
    await waitFor(() => {
      const current = screen.getByRole('switch', { name: 'Trạng thái Lê Minh Tuấn' });
      expect(current).not.toBeChecked();
      expect(current).toBeEnabled();
      expect(current.closest('tr')).toHaveClass(styles.staffInactiveRow);
    });
    expect(update).toHaveBeenLastCalledWith(7, expect.objectContaining({ isActive: false }));
    fireEvent.click(screen.getByRole('switch', { name: 'Trạng thái Lê Minh Tuấn' }));
    await waitFor(() => {
      const current = screen.getByRole('switch', { name: 'Trạng thái Lê Minh Tuấn' });
      expect(current).toBeChecked();
      expect(current.closest('tr')).not.toHaveClass(styles.staffInactiveRow);
    });
    expect(update).toHaveBeenLastCalledWith(7, expect.objectContaining({ isActive: true }));
    expect(getEmployees).toHaveBeenCalledTimes(listCalls);
  });

  it('prevents repeated status requests and preserves state when the update fails', async () => {
    const worker = { id: 7, fullName: 'Lê Minh Tuấn', email: 'tuan@smartfarm.com', roleName: 'ROLE_FARM_WORKER', isActive: true };
    vi.spyOn(userService, 'getProfile').mockResolvedValue({ fullName: 'Admin', email: 'admin@farmshift.local', role: 'ROLE_FARM_OWNER' });
    vi.spyOn(employeeService, 'getEmployees').mockResolvedValue([worker]);
    let fail;
    const update = vi.spyOn(employeeService, 'updateEmployee').mockImplementation(() => new Promise((_, reject) => { fail = reject; }));
    render(<MemoryRouter><AuthProvider><NotificationProvider><AccountView /></NotificationProvider></AuthProvider></MemoryRouter>);
    const toggle = await screen.findByRole('switch', { name: 'Trạng thái Lê Minh Tuấn' });
    fireEvent.click(toggle);
    fireEvent.click(toggle);
    expect(toggle).not.toBeChecked();
    expect(toggle.closest('tr')).toHaveClass(styles.staffInactiveRow);
    expect(screen.getByTestId('responsive-table')).toBeInTheDocument();
    expect(screen.queryByText('Đang tải dữ liệu...')).not.toBeInTheDocument();
    expect(toggle).toBeDisabled();
    expect(update).toHaveBeenCalledTimes(1);
    await act(async () => { fail(new Error('network unavailable')); });
    await waitFor(() => expect(toggle).toBeEnabled());
    expect(toggle).toBeChecked();
    expect(toggle.closest('tr')).not.toHaveClass(styles.staffInactiveRow);
  });

  it('renders mobile employee cards instead of clipped horizontal table on narrow viewports', async () => {
    const origWidth = window.innerWidth;
    Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 390 });
    try {
      vi.spyOn(userService, 'getProfile').mockResolvedValue({
        fullName: 'Admin', email: 'admin@farmshift.local', role: 'ROLE_FARM_OWNER',
      });
      vi.spyOn(employeeService, 'getEmployees').mockResolvedValue([
        { id: 1, fullName: 'Admin', email: 'hiepgacute1989@gmail.com', phone: '0989149421', roleName: 'ROLE_FARM_OWNER', isActive: true },
        { id: 7, fullName: 'Lê Minh Tuấn', email: 'tuan@smartfarm.com', phone: '0966333447', roleName: 'ROLE_FARM_WORKER', barnAssigned: 'Nhà B1', isActive: true },
      ]);

      render(
        <MemoryRouter>
          <AuthProvider>
            <NotificationProvider>
              <AccountView />
            </NotificationProvider>
          </AuthProvider>
        </MemoryRouter>
      );

      const cards = await screen.findAllByTestId('responsive-mobile-card');
      expect(cards).toHaveLength(2);
      expect(screen.queryByTestId('responsive-table')).not.toBeInTheDocument();
      expect(screen.getByText('Lê Minh Tuấn')).toBeInTheDocument();
      expect(screen.getByText('tuan@smartfarm.com')).toBeInTheDocument();
      expect(screen.getByText('0966333447')).toBeInTheDocument();
      expect(screen.getAllByRole('button', { name: /Chỉnh sửa/i })).toHaveLength(2);
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: origWidth });
    }
  });
});
