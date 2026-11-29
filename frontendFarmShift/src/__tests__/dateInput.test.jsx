import { useState } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { DateInput } from '../components/DateInput/DateInput';

function Form({ save }) {
  const [date, setDate] = useState('2026-10-15');
  return <form onSubmit={event => { event.preventDefault(); save(date); }}>
    <label htmlFor="date">Ngày xuất chuồng</label>
    <DateInput id="date" value={date} onChange={setDate} required />
    <button>Lưu</button>
  </form>;
}

describe('Vietnamese date entry', () => {
  it('displays OCR dates day first and refreshes when another document is loaded', () => {
    const { rerender } = render(<DateInput value="2026-10-15" onChange={() => {}} />);
    expect(screen.getByRole('textbox')).toHaveValue('15/10/2026');
    rerender(<DateInput value="2026-11-02" onChange={() => {}} />);
    expect(screen.getByRole('textbox')).toHaveValue('02/11/2026');
  });

  it('submits an unambiguous ISO date after typing day/month/year', () => {
    const save = vi.fn();
    render(<Form save={save} />);
    fireEvent.change(screen.getByLabelText('Ngày xuất chuồng'), { target: { value: '2/11/2026' } });
    fireEvent.blur(screen.getByRole('textbox'));
    expect(screen.getByRole('textbox')).toHaveValue('02/11/2026');
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
    expect(save).toHaveBeenCalledWith('2026-11-02');
  });

  it('blocks impossible dates and accepts February 29 only in a leap year', () => {
    const save = vi.fn();
    render(<Form save={save} />);
    const input = screen.getByRole('textbox');
    for (const value of ['31/04/2026', '29/02/2026', '10/15/2026', '15/10/']) {
      fireEvent.change(input, { target: { value } });
      expect(input).toHaveValue(value);
      expect(input).toBeInvalid();
      fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
    }
    expect(save).not.toHaveBeenCalled();
    fireEvent.change(input, { target: { value: '29/02/2028' } });
    expect(input).toBeValid();
    fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
    expect(save).toHaveBeenCalledWith('2028-02-29');
  });

  it('keeps calendar selection and the visible date synchronized', () => {
    render(<Form save={() => {}} />);
    fireEvent.change(screen.getByLabelText('Chọn ngày'), { target: { value: '2026-12-05' } });
    expect(screen.getByRole('textbox')).toHaveValue('05/12/2026');
    fireEvent.change(screen.getByRole('textbox'), { target: { value: '' } });
    expect(screen.getByRole('textbox')).toBeInvalid();
    expect(screen.getByLabelText('Chọn ngày')).toHaveValue('');
  });
});
