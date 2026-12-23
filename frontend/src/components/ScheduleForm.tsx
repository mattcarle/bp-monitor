import { useMemo, useState, type FormEvent } from 'react';
import { api, ApiError, type Schedule, type ScheduleInput } from '../api';
import { addDays, defaultTimes, timestampWithYear, todayIso } from '../dates';
import { useAuth } from '../auth/AuthContext';
import DatePicker from './DatePicker';
import { FormError, Modal } from './ui';

const REMINDER_OPTIONS = [5, 10, 15, 20, 30, 45, 60];

/** Every quarter hour of the day: 00:00, 00:15, ... 23:45. Reading times are limited to these. */
const QUARTER_HOURS = Array.from({ length: 96 }, (_, i) =>
  `${String(Math.floor(i / 4)).padStart(2, '0')}:${String((i % 4) * 15).padStart(2, '0')}`);

/** Create a schedule, or edit one (`schedule` given). Shown as a sheet over the page. */
export default function ScheduleForm({ schedule, onSaved, onEmailResults, onClose }: {
  schedule?: Schedule;
  onSaved: (saved: Schedule) => void;
  onEmailResults?: () => void;
  onClose: () => void;
}) {
  const demo = useAuth().user?.demo ?? false; // the Demo account can't send emails
  const editing = schedule !== undefined;
  const frozen = schedule?.completed ?? false; // a completed schedule is read-only until it is reopened
  const locked = (schedule?.hasReadings ?? false) || frozen; // number of readings and times can't change once there are readings

  const [startDate, setStartDate] = useState(() => schedule?.startDate ?? todayIso());
  const [endDate, setEndDate] = useState(() => schedule?.endDate ?? addDays(todayIso(), 6));
  const [endTouched, setEndTouched] = useState(editing);
  const [perDay, setPerDay] = useState(schedule?.readingsPerDay ?? 2);
  const [times, setTimes] = useState<string[]>(() => schedule?.readingTimes ?? defaultTimes(2));
  const [timesTouched, setTimesTouched] = useState(false);
  const [reminders, setReminders] = useState(!demo && (schedule?.remindersEnabled ?? true));
  const [minutes, setMinutes] = useState(schedule?.reminderMinutesBefore ?? 5);
  const [notes, setNotes] = useState(schedule?.notes ?? '');
  const [excludeExtremes, setExcludeExtremes] = useState(schedule?.excludeExtremes ?? false);
  const [completed, setCompleted] = useState(schedule?.completed ?? false);
  const [submitted, setSubmitted] = useState(false);
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const errors = useMemo(() => {
    const found: Record<string, string> = {};
    if (!startDate) found.startDate = 'Start date is required';
    if (!endDate) found.endDate = 'End date is required';
    else if (startDate && endDate < startDate) found.endDate = "End date can't be before the start date";
    if (times.length !== perDay || times.some((t) => !t)) found.readingTimes = 'Enter a time for each reading';
    else if (times.some((t, i) => i > 0 && t <= times[i - 1])) {
      found.readingTimes = 'Reading times must be in order, each later than the one before';
    }
    return found;
  }, [startDate, endDate, times, perDay]);

  function changeStart(value: string) {
    setStartDate(value);
    if (!endTouched && value) setEndDate(addDays(value, 6)); // a week by default
    setServerErrors({});
  }

  function changePerDay(n: number) {
    setPerDay(n);
    const defaults = defaultTimes(n);
    // keep what the user chose; otherwise spread the readings over the waking day
    setTimes(timesTouched ? Array.from({ length: n }, (_, i) => times[i] ?? defaults[i]) : defaults);
    setServerErrors({});
  }

  function changeTime(index: number, value: string) {
    setTimesTouched(true);
    setTimes(times.map((t, i) => (i === index ? value : t)));
    setServerErrors({});
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setSubmitted(true);
    setFormError(null);
    setServerErrors({});
    if (Object.keys(errors).length) return;

    const input: ScheduleInput = {
      startDate,
      endDate,
      readingsPerDay: perDay,
      readingTimes: times,
      remindersEnabled: reminders && !demo,
      reminderMinutesBefore: minutes,
      notes: notes.trim() || null,
      completed,
      excludeExtremes,
    };
    setBusy(true);
    try {
      onSaved(schedule ? await api.updateSchedule(schedule.id, input) : await api.createSchedule(input));
    } catch (err) {
      if (err instanceof ApiError) {
        setServerErrors(err.fieldErrors);
        setFormError(Object.keys(err.fieldErrors).length ? null : err.message);
      } else {
        setFormError('Something went wrong. Please try again.');
      }
      setBusy(false);
    }
  }

  const show = (key: string) => (key === 'endDate' || submitted ? errors[key] : undefined) ?? serverErrors[key];
  const canEmail = editing && schedule.completed && completed;

  return (
    <Modal title={editing ? 'Edit schedule' : 'New schedule'} onClose={onClose} sheet dismissOnBackdrop={false}>
      <form onSubmit={onSubmit} noValidate>
        <label htmlFor="startDate">Start date</label>
        <DatePicker id="startDate" value={startDate} onChange={changeStart} invalid={!!show('startDate')} disabled={frozen} />
        {show('startDate') && <p className="error">{show('startDate')}</p>}

        <label htmlFor="endDate">End date</label>
        <DatePicker id="endDate" value={endDate} min={startDate || undefined} invalid={!!show('endDate')} disabled={frozen}
                    describedBy={show('endDate') ? 'endDate-error' : undefined}
                    onChange={(v) => { setEndTouched(true); setEndDate(v); setServerErrors({}); }} />
        {show('endDate') && <p className="error" id="endDate-error">{show('endDate')}</p>}

        <label htmlFor="perDay">Readings per day</label>
        <select id="perDay" value={perDay} disabled={locked} onChange={(e) => changePerDay(Number(e.target.value))}>
          {Array.from({ length: 12 }, (_, i) => i + 1).map((n) => <option key={n} value={n}>{n}</option>)}
        </select>

        <div className="times">
          {times.map((t, i) => (
            <div key={i}>
              <label htmlFor={`time-${i}`}>Reading {i + 1} Time</label>
              <select id={`time-${i}`} value={t} disabled={locked} onChange={(e) => changeTime(i, e.target.value)}
                      aria-invalid={show('readingTimes') ? true : undefined}>
                {(QUARTER_HOURS.includes(t) ? QUARTER_HOURS : [...QUARTER_HOURS, t].sort()).map((q) => <option key={q} value={q}>{q}</option>)}
              </select>
            </div>
          ))}
        </div>
        {show('readingTimes') && <p className="error">{show('readingTimes')}</p>}
        {frozen && <p className="hint frozen">This schedule is marked as completed, so it can't be changed. Untick "Marked as Completed" and save to edit it.</p>}
        {locked && !frozen && <p className="hint">The number of readings and their times can't be changed once readings have been entered.</p>}

        <label className="check">
          <input type="checkbox" checked={excludeExtremes} disabled={frozen} onChange={(e) => setExcludeExtremes(e.target.checked)} />
          Exclude highest and lowest readings from the average
        </label>

        <label className="check">
          <input type="checkbox" checked={reminders} disabled={frozen || demo} onChange={(e) => setReminders(e.target.checked)} />
          Email Reminders
        </label>
        {demo && <p className="hint">Reminder emails are turned off in the Demo account.</p>}
        <label htmlFor="minutes">Send reminder</label>
        <select id="minutes" value={minutes} disabled={!reminders || frozen || demo} onChange={(e) => setMinutes(Number(e.target.value))}>
          {REMINDER_OPTIONS.map((m) => <option key={m} value={m}>{m} minutes before</option>)}
        </select>
        {show('reminderMinutesBefore') && <p className="error">{show('reminderMinutesBefore')}</p>}

        <label htmlFor="notes">Notes <span className="optional">(optional)</span></label>
        <textarea id="notes" rows={3} maxLength={1000} value={notes} disabled={frozen} onChange={(e) => setNotes(e.target.value)} />
        {show('notes') && <p className="error">{show('notes')}</p>}

        {editing && (
          <div className="completion">
            <label className="check">
              <input type="checkbox" checked={completed} onChange={(e) => setCompleted(e.target.checked)} />
              Marked as Completed
            </label>
            <button type="button" className="btn secondary" disabled={!canEmail || demo} onClick={onEmailResults}>
              Email Results
            </button>
            {demo && <p className="hint">Emailing results is turned off in the Demo account.</p>}
            {completed && !schedule.completed && <p className="hint">Save the schedule to email the results.</p>}
            {schedule.lastEmailedTo && schedule.lastEmailedAt && (
              <p className="hint">
                Latest results emailed to {schedule.lastEmailedTo} on {timestampWithYear(schedule.lastEmailedAt)}.
              </p>
            )}
          </div>
        )}

        <FormError message={formError} />
        <div className="modal-actions sticky">
          <button type="button" className="btn secondary" onClick={onClose} disabled={busy}>Cancel</button>
          <button type="submit" className="btn" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
        </div>
      </form>
    </Modal>
  );
}
