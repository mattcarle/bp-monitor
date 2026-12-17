// Mirrors the server-side rules (the server is still the authority).
export const MIN_PASSWORD = 10;
export const MAX_PASSWORD = 72;

const EMAIL_RE = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

export function validateEmail(value: string): string | undefined {
  if (!value.trim()) return 'Email address is required';
  if (!EMAIL_RE.test(value.trim())) return 'User name must be a valid email address';
  return undefined;
}

export function validatePassword(value: string): string | undefined {
  if (!value) return 'Password is required';
  if (value.length < MIN_PASSWORD || value.length > MAX_PASSWORD) {
    return `Password must be between ${MIN_PASSWORD} and ${MAX_PASSWORD} characters`;
  }
  return undefined;
}

export function validateConfirm(password: string, confirm: string): string | undefined {
  return password === confirm ? undefined : 'Passwords do not match';
}

export function validateFullName(value: string): string | undefined {
  return value.trim() ? undefined : 'Full name is required';
}

export function validateDob(value: string, today: string): string | undefined {
  if (!value) return 'Date of birth is required';
  if (value >= today) return 'Date of birth must be in the past';
  if (value < '1900-01-01') return 'Please check the date of birth';
  return undefined;
}

/** Splits what the user typed into email addresses (commas, semicolons, spaces or new lines between them). */
export function splitEmails(text: string): string[] {
  return text.split(/[,;\s]+/).map((s) => s.trim()).filter(Boolean);
}

export function validateEmailList(text: string): string | undefined {
  const list = splitEmails(text);
  if (list.length === 0) return 'Enter at least one email address';
  if (list.length > 10) return 'Enter at most 10 email addresses';
  const bad = list.find((a) => !EMAIL_RE.test(a));
  return bad ? `"${bad}" is not a valid email address` : undefined;
}
