import { useState, type FormEvent } from 'react';
import { api, ApiError, type Cell } from '../api';
import { tableDate } from '../dates';
import { FormError, Modal } from './ui';

function check(sys: string, dia: string): Record<string, string> {
  const errors: Record<string, string> = {};
  const s = Number(sys);
  const d = Number(dia);
  if (!/^\d+$/.test(sys)) errors.systolic = 'Enter the top number';
  else if (s < 50 || s > 300) errors.systolic = 'Systolic must be between 50 and 300';
  if (!/^\d+$/.test(dia)) errors.diastolic = 'Enter the bottom number';
  else if (d < 30 || d > 200) errors.diastolic = 'Diastolic must be between 30 and 200';
  if (!errors.systolic && !errors.diastolic && s <= d) errors.systolic = 'Systolic must be higher than diastolic';
  return errors;
}

/** Enter, change or clear the reading for one day and time. */
export default function ReadingDialog({ scheduleId, date, slot, time, cell, onSaved, onClose }: {
  scheduleId: number;
  date: string;
  slot: number;
  time: string;
  cell: Cell;
  onSaved: () => void;
  onClose: () => void;
}) {
  const existing = cell.status === 'ENTERED';
  const [systolic, setSystolic] = useState(existing ? String(cell.systolic) : '');
  const [diastolic, setDiastolic] = useState(existing ? String(cell.diastolic) : '');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setFormError(null);
    try {
      await action();
      onSaved();
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors);
        setFormError(Object.keys(err.fieldErrors).length ? null : err.message);
      } else {
        setFormError('Something went wrong. Please try again.');
      }
      setBusy(false);
    }
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    const found = check(systolic, diastolic);
    setErrors(found);
    if (Object.keys(found).length) return;
    void run(() => api.saveReading(scheduleId, date, slot, Number(systolic), Number(diastolic)));
  }

  return (
    <Modal title={existing ? 'Change reading' : 'Enter reading'} onClose={onClose}>
      <p className="sub reading-when">{tableDate(date)} · {time}</p>
      <form onSubmit={onSubmit} noValidate>
        <div className="bp-inputs">
          <div>
            <label htmlFor="systolic">Systolic</label>
            <input id="systolic" inputMode="numeric" pattern="[0-9]*" autoComplete="off" autoFocus placeholder="120"
                   value={systolic} onChange={(e) => setSystolic(e.target.value.replace(/\D/g, '').slice(0, 3))}
                   aria-invalid={errors.systolic ? true : undefined} />
          </div>
          <span className="slash" aria-hidden="true">/</span>
          <div>
            <label htmlFor="diastolic">Diastolic</label>
            <input id="diastolic" inputMode="numeric" pattern="[0-9]*" autoComplete="off" placeholder="80"
                   value={diastolic} onChange={(e) => setDiastolic(e.target.value.replace(/\D/g, '').slice(0, 3))}
                   aria-invalid={errors.diastolic ? true : undefined} />
          </div>
        </div>
        {errors.systolic && <p className="error">{errors.systolic}</p>}
        {errors.diastolic && <p className="error">{errors.diastolic}</p>}
        <FormError message={formError} />
        <div className="modal-actions">
          <button type="button" className="btn secondary" onClick={onClose}>Cancel</button>
          <button type="submit" className="btn" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
        </div>
        {existing && (
          <button type="button" className="link-btn danger clear-reading" disabled={busy}
                  onClick={() => void run(() => api.deleteReading(scheduleId, date, slot))}>
            Clear this reading
          </button>
        )}
      </form>
    </Modal>
  );
}
