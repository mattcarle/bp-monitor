import { useState, type FormEvent } from 'react';
import { api, ApiError, type Schedule } from '../api';
import { splitEmails, validateEmailList } from '../validation';
import { FormError, Modal } from './ui';

/** Asks who to email a completed schedule's results to, and sends them. */
export default function EmailResultsDialog({ schedule, defaultRecipient, intro, onSent, onClose }: {
  schedule: Schedule;
  defaultRecipient: string;
  /** shown above the box, e.g. "Marked as complete." */
  intro?: string;
  onSent: (updated: Schedule) => void;
  onClose: () => void;
}) {
  const [text, setText] = useState(schedule.lastEmailedTo ?? defaultRecipient);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const found = validateEmailList(text);
    setError(found ?? null);
    if (found) return;
    setBusy(true);
    try {
      onSent(await api.emailResults(schedule.id, splitEmails(text)));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
      setBusy(false);
    }
  }

  return (
    <Modal title="Email the results?" onClose={onClose} dismissOnBackdrop={false}>
      {intro && <p className="notice">{intro}</p>}
      <p>
        Send the readings for <strong>{schedule.name}</strong> as a table, with your name, date of birth and gender.
      </p>
      <form onSubmit={onSubmit} noValidate>
        <label htmlFor="recipients">Send to</label>
        <textarea id="recipients" rows={2} value={text} onChange={(e) => setText(e.target.value)} autoFocus
                  autoCapitalize="none" autoCorrect="off" spellCheck={false} inputMode="email"
                  aria-invalid={error ? true : undefined} />
        <p className="hint">One or more email addresses, separated by commas.</p>
        <FormError message={error} />
        <div className="modal-actions">
          <button type="button" className="btn secondary" onClick={onClose} disabled={busy}>Not now</button>
          <button type="submit" className="btn" disabled={busy}>{busy ? 'Sending…' : 'Send email'}</button>
        </div>
      </form>
    </Modal>
  );
}
