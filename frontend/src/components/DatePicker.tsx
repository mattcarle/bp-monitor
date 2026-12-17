import { pickerDate } from '../dates';

/**
 * A date picker that shows the date with its day of the week ("Thu 17 Dec 2026"), which a native date input cannot.
 * The browser's own date input sits invisibly over the button, so a tap opens the phone's native picker, and the
 * input keeps the date within `min` and `max`. `id` is the id of the input, so a label can point at it.
 */
export default function DatePicker({ id, value, min, max, onChange, invalid, describedBy, disabled }: {
  id: string; value: string; min?: string; max?: string; onChange: (value: string) => void;
  invalid?: boolean; describedBy?: string; disabled?: boolean;
}) {
  return (
    <div className="date-picker">
      <div className="date-display" aria-hidden="true" data-invalid={invalid ? 'true' : undefined}>
        <span>{pickerDate(value)}</span>
        <svg className="date-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
             strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <rect x="3" y="5" width="18" height="16" rx="2" /><path d="M3 10h18M8 3v4M16 3v4" />
        </svg>
      </div>
      <input id={id} type="date" className="date-native" value={value} min={min} max={max} disabled={disabled}
             aria-invalid={invalid ? true : undefined} aria-describedby={describedBy}
             onChange={(e) => onChange(e.target.value)}
             // desktop browsers focus a segment of the field on a click; open the calendar instead
             onClick={(e) => { try { e.currentTarget.showPicker?.(); } catch { /* not allowed right now */ } }} />
    </div>
  );
}
