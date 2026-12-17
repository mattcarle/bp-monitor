import { useEffect, useId, useRef, useState, type InputHTMLAttributes, type ReactNode } from 'react';
import { Link } from 'react-router-dom';

export function Card({ title, subtitle, children }: { title: string; subtitle?: string; children: ReactNode }) {
  return (
    <main className="card auth-card">
      <h1>{title}</h1>
      {subtitle && <p className="sub">{subtitle}</p>}
      {children}
    </main>
  );
}

interface FieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'onChange'> {
  label: string;
  id: string;
  value: string;
  onChange: (value: string) => void;
  error?: string;
}

function EyeIcon({ off }: { off: boolean }) {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"
         strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
      <circle cx="12" cy="12" r="3" />
      {off && <line x1="3" y1="3" x2="21" y2="21" />}
    </svg>
  );
}

export function Field({ label, id, value, onChange, error, type, ...rest }: FieldProps) {
  const [visible, setVisible] = useState(false);
  const isPassword = type === 'password';

  const input = (
    <input
      id={id}
      type={isPassword && visible ? 'text' : type}
      value={value}
      onChange={(e) => onChange(e.target.value)}
      aria-invalid={error ? true : undefined}
      aria-describedby={error ? `${id}-error` : undefined}
      {...rest}
    />
  );

  return (
    <>
      <label htmlFor={id}>{label}</label>
      {isPassword ? (
        <div className="input-wrap">
          {input}
          <button type="button" className="eye" onClick={() => setVisible((v) => !v)}
                  aria-label={visible ? 'Hide password' : 'Show password'} aria-pressed={visible}
                  title={visible ? 'Hide password' : 'Show password'}>
            <EyeIcon off={visible} />
          </button>
        </div>
      ) : (
        input
      )}
      {error && <p className="error" id={`${id}-error`}>{error}</p>}
    </>
  );
}

export function FormError({ message }: { message?: string | null }) {
  return message ? <p className="error form-error" role="alert">{message}</p> : null;
}

export function SubmitButton({ busy, children }: { busy: boolean; children: ReactNode }) {
  return (
    <button className="btn" type="submit" disabled={busy}>
      {busy ? 'Please wait…' : children}
    </button>
  );
}

export function MessageCard({ title, text, link }: { title: string; text: string; link?: { to: string; label: string } }) {
  return (
    <Card title={title}>
      <p>{text}</p>
      <Link className="btn" to={link?.to ?? '/login'}>{link?.label ?? 'Go to login'}</Link>
    </Card>
  );
}

/**
 * A modal dialog. Render it only while it should be shown: it opens on mount and closes on unmount, so each use starts
 * with fresh state. Escape calls onClose; so does a click outside it, unless dismissOnBackdrop is false (for forms,
 * where a stray tap shouldn't throw the input away).
 */
export function Modal({ title, onClose, sheet, dismissOnBackdrop = true, children }: {
  title: string;
  onClose: () => void;
  /** on a phone, slides up from the bottom and fills the width */
  sheet?: boolean;
  dismissOnBackdrop?: boolean;
  children: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (!dialog.open) dialog.showModal();
    return () => { if (dialog.open) dialog.close(); };
  }, []);

  return (
    <dialog
      ref={ref}
      className={sheet ? 'modal sheet' : 'modal'}
      aria-labelledby={titleId}
      onCancel={(e) => { e.preventDefault(); onClose(); }}
      onClick={(e) => { if (dismissOnBackdrop && e.target === e.currentTarget) onClose(); }}
    >
      <div className="modal-body">
        <h2 id={titleId}>{title}</h2>
        {children}
      </div>
    </dialog>
  );
}

/** A modal confirmation. The focus starts on Cancel so that Enter does not confirm by accident. */
export function ConfirmDialog({ title, confirmLabel = 'Confirm', cancelLabel = 'Cancel', danger, busy, error, onConfirm, onCancel, children }: {
  title: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
  busy?: boolean;
  error?: string | null;
  onConfirm: () => void;
  onCancel: () => void;
  children: ReactNode;
}) {
  return (
    <Modal title={title} onClose={onCancel}>
      {children}
      <FormError message={error} />
      <div className="modal-actions">
        <button type="button" className="btn secondary" autoFocus onClick={onCancel}>{cancelLabel}</button>
        <button type="button" className={danger ? 'btn danger' : 'btn'} disabled={busy} onClick={onConfirm}>
          {busy ? 'Please wait…' : confirmLabel}
        </button>
      </div>
    </Modal>
  );
}
