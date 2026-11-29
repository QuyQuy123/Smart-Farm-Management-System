import { useId, useState } from 'react';
import { CalendarDays } from 'lucide-react';
import { getSystemMessage } from '../../constants/systemMessages';
import styles from './DateInput.module.css';

const displayDate = value => /^\d{4}-\d{2}-\d{2}$/.test(value)
  ? value.split('-').reverse().join('/') : '';

const parseDate = text => {
  const match = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(text);
  if (!match) return '';
  const [, day, month, year] = match;
  const date = new Date(0);
  date.setUTCFullYear(Number(year), Number(month) - 1, Number(day));
  if (Number(year) < 1 || date.getUTCFullYear() !== Number(year)
    || date.getUTCMonth() !== Number(month) - 1 || date.getUTCDate() !== Number(day)) return '';
  return `${year}-${month.padStart(2, '0')}-${day.padStart(2, '0')}`;
};

/** Vietnamese display and keyboard entry; the controlled value remains YYYY-MM-DD. */
export function DateInput({ id, value = '', onChange, required = false, disabled = false,
  calendarLabel = 'Chọn ngày', className = '' }) {
  const generatedId = useId();
  const hintId = `${id || generatedId}-format`;
  const [draft, setDraft] = useState({ value, text: displayDate(value) });
  if (draft.value !== value) {
    setDraft({ value, text: displayDate(value) });
  }

  const changeDate = (text, iso) => {
    setDraft({ value: iso, text });
    onChange(iso);
  };

  return <div className={styles.wrapper}>
    <input
      id={id}
      type="text"
      autoComplete="off"
      placeholder="dd/mm/yyyy"
      aria-describedby={hintId}
      className={`farmshift-form-control ${styles.textInput} ${className}`}
      required={required}
      disabled={disabled}
      maxLength={10}
      value={draft.text}
      ref={node => node?.setCustomValidity(draft.text && !parseDate(draft.text) ? getSystemMessage('MSG07') : '')}
      onChange={event => changeDate(event.target.value, parseDate(event.target.value))}
      onBlur={() => {
        const iso = parseDate(draft.text);
        if (iso) setDraft({ value: iso, text: displayDate(iso) });
      }}
    />
    <span id={hintId} className={styles.srOnly}>Định dạng ngày/tháng/năm</span>
    <span className={styles.calendar}>
      <CalendarDays size={18} aria-hidden="true" />
      <input
        type="date"
        lang="vi"
        aria-label={calendarLabel}
        className={styles.nativePicker}
        disabled={disabled}
        value={value}
        onChange={event => changeDate(displayDate(event.target.value), event.target.value)}
      />
    </span>
  </div>;
}
