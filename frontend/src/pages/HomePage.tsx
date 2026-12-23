import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, ApiError, loginUrl, type Grid, type Schedule, type ScheduleInput } from '../api';
import { useAuth } from '../auth/AuthContext';
import EmailResultsDialog from '../components/EmailResultsDialog';
import ReadingDialog from '../components/ReadingDialog';
import ReadingsTable, { summaryText } from '../components/ReadingsTable';
import ScheduleForm from '../components/ScheduleForm';
import { ConfirmDialog } from '../components/ui';
import { timestampWithYear, todayIso } from '../dates';

type Dialog =
  | { kind: 'form'; mode: 'create' | 'edit' }
  | { kind: 'reading'; date: string; slot: number }
  | { kind: 'confirmComplete' }
  | { kind: 'confirmDelete' };

const LAST_KEY = 'bp-monitor.schedule';

function toInput(s: Schedule, completed: boolean): ScheduleInput {
  return {
    startDate: s.startDate,
    endDate: s.endDate,
    readingsPerDay: s.readingsPerDay,
    readingTimes: s.readingTimes,
    remindersEnabled: s.remindersEnabled,
    reminderMinutesBefore: s.reminderMinutesBefore,
    notes: s.notes,
    completed,
    excludeExtremes: s.excludeExtremes,
  };
}

/** The schedule to show first: the one that includes today, else the latest one that has started, else the first. */
function initialSchedule(schedules: Schedule[]): number | null {
  if (schedules.length === 0) return null;
  const remembered = Number(localStorage.getItem(LAST_KEY));
  if (schedules.some((s) => s.id === remembered)) return remembered;
  const today = todayIso();
  const current = schedules.find((s) => s.startDate <= today && today <= s.endDate);
  if (current) return current.id;
  const started = schedules.filter((s) => s.startDate <= today);
  return (started.length ? started[started.length - 1] : schedules[0]).id;
}

export default function HomePage() {
  const { user, hasPasskey, logout } = useAuth();
  const [params, setParams] = useSearchParams();
  const [schedules, setSchedules] = useState<Schedule[] | null>(null);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [grid, setGrid] = useState<Grid | null>(null);
  const [showTimestamps, setShowTimestamps] = useState(false);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  // the email-results question can sit on top of the schedule form, so it is not part of `dialog`
  const [emailDialog, setEmailDialog] = useState<{ intro?: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [dialogError, setDialogError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  // the cell an emailed reminder pointed at; opened once the schedule has loaded
  const pendingLink = useRef<{ date: string; slot: number } | null>(null);
  const selectedRef = useRef<number | null>(null);
  selectedRef.current = selectedId;

  const fail = useCallback((e: unknown) => setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.'), []);

  const loadGrid = useCallback(async (id: number) => {
    try {
      const g = await api.grid(id);
      if (selectedRef.current === id) {
        setGrid(g);
        setError(null);
      }
    } catch (e) {
      if (selectedRef.current === id) fail(e);
    }
  }, [fail]);

  const loadSchedules = useCallback(async (prefer?: number | null) => {
    const list = await api.schedules();
    setSchedules(list);
    return list.some((s) => s.id === prefer) ? prefer! : null;
  }, []);

  // first load: schedules, then the one an emailed link points at (or the default)
  useEffect(() => {
    if (params.get('passkey') === 'added') setNotice('Passkey added. Next time, choose "Sign in with Passkey" on the login page.');
    const linked = Number(params.get('schedule'));
    const date = params.get('date');
    const slot = Number(params.get('slot'));
    loadSchedules(linked || null)
      .then((found) => {
        if (found && date && /^\d{4}-\d{2}-\d{2}$/.test(date) && Number.isInteger(slot)) {
          pendingLink.current = { date, slot };
        }
        setParams({}, { replace: true });
        return api.schedules().then((list) => { setSelectedId(found ?? initialSchedule(list)); });
      })
      .catch(fail);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // the user's time zone drives reminders and what counts as "missing": keep it in step with the device
  useEffect(() => {
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    if (user && zone && zone !== user.timeZone) void api.setTimeZone(zone).catch(() => undefined);
  }, [user]);

  useEffect(() => {
    if (selectedId === null) { setGrid(null); return; }
    localStorage.setItem(LAST_KEY, String(selectedId));
    setGrid(null);
    void loadGrid(selectedId);
  }, [selectedId, loadGrid]);

  // missing / pending change with the time of day: refresh when the page comes back and every minute
  useEffect(() => {
    const refresh = () => { if (selectedRef.current !== null && document.visibilityState === 'visible') void loadGrid(selectedRef.current); };
    const timer = window.setInterval(refresh, 60_000);
    document.addEventListener('visibilitychange', refresh);
    return () => { window.clearInterval(timer); document.removeEventListener('visibilitychange', refresh); };
  }, [loadGrid]);

  // open the reading an emailed reminder pointed at
  useEffect(() => {
    const link = pendingLink.current;
    if (grid && link) {
      pendingLink.current = null;
      const inRange = !grid.schedule.completed && grid.rows.some((r) => r.date === link.date) && link.slot >= 0 && link.slot < grid.times.length;
      if (inRange) setDialog({ kind: 'reading', date: link.date, slot: link.slot });
    }
  }, [grid]);

  useEffect(() => {
    if (!notice) return;
    const timer = window.setTimeout(() => setNotice(null), 7000);
    return () => window.clearTimeout(timer);
  }, [notice]);

  const schedule = grid && grid.schedule.id === selectedId ? grid.schedule : schedules?.find((s) => s.id === selectedId) ?? null;
  const outstanding = grid ? grid.summary.missing + grid.summary.pending : 0;
  const readingCell = useMemo(() => {
    if (dialog?.kind !== 'reading' || !grid) return null;
    return grid.rows.find((r) => r.date === dialog.date)?.cells[dialog.slot] ?? null;
  }, [dialog, grid]);

  function close() {
    setDialog(null);
    setDialogError(null);
  }

  /** Re-reads the schedule list (names, flags) and the table. */
  async function reloadAll(id: number | null = selectedId) {
    await loadSchedules(id);
    if (id !== null) await loadGrid(id);
  }

  async function scheduleSaved(saved: Schedule) {
    close();
    await loadSchedules(saved.id);
    if (saved.id === selectedId) await loadGrid(saved.id);
    else setSelectedId(saved.id);
    setNotice(`Saved ${saved.name}.`);
  }

  async function markComplete() {
    if (!schedule) return;
    setBusy(true);
    setDialogError(null);
    try {
      const saved = await api.updateSchedule(schedule.id, toInput(schedule, true));
      await reloadAll(saved.id);
      close();
      if (!user?.demo) setEmailDialog({ intro: 'Marked as complete.' }); // the Demo account can't send emails
    } catch (e) {
      setDialogError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  async function deleteSchedule() {
    if (!schedule) return;
    setBusy(true);
    setDialogError(null);
    try {
      await api.deleteSchedule(schedule.id);
      const list = await api.schedules();
      setSchedules(list);
      setSelectedId(initialSchedule(list.filter((s) => s.id !== schedule.id)));
      close();
      setNotice(`Deleted ${schedule.name}.`);
    } catch (e) {
      setDialogError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1 className="brand">
          <svg width="22" height="22" viewBox="0 0 32 32" aria-hidden="true">
            <path d="M16 26s-9-5.6-9-12a5 5 0 0 1 9-3 5 5 0 0 1 9 3c0 6.400-9 12-9 12z" fill="currentColor" />
          </svg>
          BP Monitor
        </h1>
        {!hasPasskey && (
          <a className="link-btn passkey-link" href={loginUrl(undefined, false, true)}>Create Passkey</a>
        )}
        <div className="account">
          <button type="button" className="icon-btn" onClick={() => void logout()} title="Log out" aria-label="Log out">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9" />
            </svg>
          </button>
          <span className="who">{user?.fullName.split(/\s+/)[0]}</span>
        </div>
      </header>

      <main className="page">
        {user?.demo && (
          <p className="banner" role="note">
            You're using the Demo account. Emails are turned off, and your changes are reset every night.
          </p>
        )}
        {notice && <p className="notice banner" role="status">{notice}</p>}
        {error && <p className="error banner" role="alert">{error}</p>}

        {schedules === null ? (
          <p className="muted">Loading…</p>
        ) : schedules.length === 0 ? (
          <section className="card empty">
            <h2>Start with a schedule</h2>
            <p>A schedule is the period you'll be recording over, and the times of day you take a reading.</p>
            <button type="button" className="btn" onClick={() => setDialog({ kind: 'form', mode: 'create' })}>Create a schedule</button>
          </section>
        ) : (
          <>
            <section className="card schedule-picker">
              <label htmlFor="schedule">Schedule</label>
              <select id="schedule" value={selectedId ?? ''} onChange={(e) => setSelectedId(Number(e.target.value))}>
                {schedules.map((s) => <option key={s.id} value={s.id}>{s.name}{s.completed ? ' ✓' : ''}</option>)}
              </select>
              <div className="actions">
                <button type="button" className="btn small secondary" onClick={() => setDialog({ kind: 'form', mode: 'create' })}>New</button>
                <button type="button" className="btn small secondary" disabled={!schedule} onClick={() => setDialog({ kind: 'form', mode: 'edit' })}>Edit</button>
                <button type="button" className="btn small secondary danger-outline" disabled={!schedule} onClick={() => setDialog({ kind: 'confirmDelete' })}>Delete</button>
              </div>
            </section>

            <section className="card readings">
              {!grid ? (
                <p className="muted">Loading readings…</p>
              ) : (
                <>
                  <ReadingsTable grid={grid} showTimestamps={showTimestamps} locked={grid.schedule.completed}
                                 onSelect={(date, slot) => setDialog({ kind: 'reading', date, slot })} />
                  <p className="summary" aria-live="polite">{summaryText(grid.summary)}</p>
                  <ul className="legend" aria-label="Key">
                    <li><span className="swatch high" />Highest</li>
                    <li><span className="swatch low" />Lowest</li>
                    <li><span className="swatch due" />Due</li>
                    <li><span className="swatch missing" />Missing</li>
                  </ul>
                  <label className="check">
                    <input type="checkbox" checked={showTimestamps} onChange={(e) => setShowTimestamps(e.target.checked)} />
                    Show Timestamps
                  </label>
                  {grid.schedule.notes && <p className="notes"><strong>Notes:</strong> {grid.schedule.notes}</p>}
                </>
              )}
            </section>

            {grid && (
              <section className="card complete">
                {grid.schedule.completed ? (
                  <>
                    <p className="done">✓ This schedule is marked as complete.</p>
                    <p className="hint">It can't be changed. To edit it, choose Edit and untick Marked as Completed.</p>
                    {grid.schedule.lastEmailedTo && grid.schedule.lastEmailedAt && (
                      <p className="hint">Latest results emailed to {grid.schedule.lastEmailedTo} on {timestampWithYear(grid.schedule.lastEmailedAt)}.</p>
                    )}
                    <button type="button" className="btn secondary" disabled={user?.demo}
                            title={user?.demo ? 'Emailing results is turned off in the Demo account' : undefined}
                            onClick={() => setEmailDialog({})}>Email Results</button>
                    {user?.demo && <p className="hint">Emailing results is turned off in the Demo account.</p>}
                  </>
                ) : (
                  <button type="button" className="btn" disabled={busy}
                          onClick={() => (outstanding > 0 ? setDialog({ kind: 'confirmComplete' }) : void markComplete())}>
                    {busy ? 'Please wait…' : 'Mark As Complete'}
                  </button>
                )}
              </section>
            )}
          </>
        )}
      </main>

      {dialog?.kind === 'form' && (
        <ScheduleForm
          schedule={dialog.mode === 'edit' ? schedule ?? undefined : undefined}
          onSaved={(s) => void scheduleSaved(s)}
          onEmailResults={() => setEmailDialog({})}
          onClose={close}
        />
      )}
      {dialog?.kind === 'reading' && grid && readingCell && (
        <ReadingDialog scheduleId={grid.schedule.id} date={dialog.date} slot={dialog.slot} time={grid.times[dialog.slot]}
                       cell={readingCell} onClose={close}
                       onSaved={() => { close(); void loadGrid(grid.schedule.id); }} />
      )}
      {dialog?.kind === 'confirmComplete' && grid && (
        <ConfirmDialog title="Mark as complete?" confirmLabel="Mark As Complete" busy={busy} error={dialogError}
                       onConfirm={() => void markComplete()} onCancel={close}>
          <p className="warning">
            ⚠ This schedule still has {grid.summary.missing} missing and {grid.summary.pending} pending reading{outstanding === 1 ? '' : 's'}.
          </p>
          <p>Mark it as complete anyway?</p>
        </ConfirmDialog>
      )}
      {dialog?.kind === 'confirmDelete' && schedule && (
        <ConfirmDialog title="Delete schedule?" confirmLabel="Delete" danger busy={busy} error={dialogError}
                       onConfirm={() => void deleteSchedule()} onCancel={close}>
          <p>Delete <strong>{schedule.name}</strong>{schedule.hasReadings ? ' and all of its readings' : ''}? This can't be undone.</p>
        </ConfirmDialog>
      )}
      {emailDialog && schedule && (
        <EmailResultsDialog schedule={schedule} defaultRecipient={user?.email ?? ''} intro={emailDialog.intro}
                            onClose={() => setEmailDialog(null)}
                            onSent={(updated) => {
                              setSchedules((list) => list?.map((s) => (s.id === updated.id ? updated : s)) ?? list);
                              void loadGrid(updated.id);
                              setEmailDialog(null);
                              setNotice(`Results emailed to ${updated.lastEmailedTo}.`);
                            }} />
      )}
    </div>
  );
}
