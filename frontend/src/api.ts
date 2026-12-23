export type Gender = 'MALE' | 'FEMALE';

export interface UserInfo {
  username: string;
  email: string;
  fullName: string;
  dateOfBirth: string;
  gender: Gender;
  timeZone: string;
  /** The shared Demo account: no emails (reminders or results), and its data is reset every night. */
  demo: boolean;
}

/** Logged in at the shared identity provider, but no profile in this app yet. */
export interface PendingProfile {
  email: string;
  fullName: string | null;
}

export interface SessionStatus {
  user: UserInfo | null;
  pendingProfile: PendingProfile | null;
  /** The user already has a passkey (so "Create Passkey" is not offered). */
  hasPasskey: boolean;
}

export interface ProfileInput {
  fullName: string;
  dateOfBirth: string;
  gender: Gender;
  timeZone: string;
}

export interface Schedule {
  id: number;
  name: string;
  startDate: string;
  endDate: string;
  readingsPerDay: number;
  readingTimes: string[];
  remindersEnabled: boolean;
  reminderMinutesBefore: number;
  notes: string | null;
  completed: boolean;
  excludeExtremes: boolean;
  lastEmailedTo: string | null;
  lastEmailedAt: string | null;
  /** if any readings are entered, the number of readings and their times are fixed */
  hasReadings: boolean;
}

export interface ScheduleInput {
  startDate: string;
  endDate: string;
  readingsPerDay: number;
  readingTimes: string[];
  remindersEnabled: boolean;
  reminderMinutesBefore: number;
  notes: string | null;
  completed: boolean;
  excludeExtremes: boolean;
}

/** DUE: not entered, past its reminder time, next reading not yet due (counted as pending) */
export type CellStatus = 'ENTERED' | 'MISSING' | 'DUE' | 'PENDING';

export interface Cell {
  status: CellStatus;
  systolic: number | null;
  diastolic: number | null;
  enteredAt: string | null;
  extreme: 'HIGH' | 'LOW' | null;
}

export interface Average {
  systolic: number;
  diastolic: number;
}

export interface Grid {
  schedule: Schedule;
  times: string[];
  rows: { date: string; cells: Cell[] }[];
  /** per reading time; null where there are no readings */
  averages: (Average | null)[];
  overall: Average | null;
  summary: { readings: number; missing: number; pending: number };
}

export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public fieldErrors: Record<string, string> = {},
  ) {
    super(message);
  }
}

/** Spring sets the XSRF-TOKEN cookie; state-changing requests must echo it in a header. */
function csrfToken(): string | undefined {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
  return match ? decodeURIComponent(match[1]) : undefined;
}

let onUnauthorized: (() => void) | undefined;

/** Registers what to do when the server says the session is no longer valid. */
export function setUnauthorizedHandler(handler: (() => void) | undefined) {
  onUnauthorized = handler;
}

interface RequestOptions {
  json?: unknown;
  form?: Record<string, string>;
}

/** The app is served under a path prefix (Vite's `base`); API calls carry it too. */
const API = `${import.meta.env.BASE_URL.replace(/\/$/, '')}/api`;

async function request<T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', url: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  let body: BodyInit | undefined;

  if (options.json !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.json);
  } else if (options.form) {
    body = new URLSearchParams(options.form); // browser sets the form content type
  }
  if (method !== 'GET') {
    const token = csrfToken();
    if (token) headers['X-XSRF-TOKEN'] = token;
  }

  let response: Response;
  try {
    response = await fetch(url, { method, headers, body, credentials: 'same-origin' });
  } catch {
    throw new ApiError(0, 'Cannot reach the server. Please try again.');
  }

  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    let fieldErrors: Record<string, string> = {};
    try {
      const data = await response.json();
      if (typeof data.message === 'string' && data.message) message = data.message;
      if (data.fieldErrors) fieldErrors = data.fieldErrors;
    } catch {
      /* non-JSON error body */
    }
    // A 401 from anywhere but the auth endpoints means the session has expired.
    if (response.status === 401 && !url.startsWith(`${API}/auth/`)) onUnauthorized?.();
    throw new ApiError(response.status, message, fieldErrors);
  }

  if (response.status === 204) return undefined as T;
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/**
 * The address that starts a login at the identity provider (a full page navigation, not a fetch). `returnTo` is an
 * in-app path to come back to; `register` opens the registration form instead of the login form; `passkey` also
 * has the identity provider offer to add a passkey to the account.
 */
export function loginUrl(returnTo?: string, register = false, passkey = false): string {
  const params = new URLSearchParams();
  if (returnTo && returnTo !== '/') params.set('returnTo', returnTo);
  if (register) params.set('register', '1');
  if (passkey) params.set('passkey', '1');
  const query = params.toString();
  return `${API}/auth/login${query ? `?${query}` : ''}`;
}

export const api = {
  status: () => request<SessionStatus>('GET', `${API}/auth/status`),
  /** Where to send the browser to log out of the identity provider too. */
  logout: () => request<{ logoutUrl: string }>('POST', `${API}/auth/logout`),
  createProfile: (input: ProfileInput) => request<UserInfo>('POST', `${API}/me/profile`, { json: input }),

  setTimeZone: (timeZone: string) => request<void>('PUT', `${API}/me/time-zone`, { json: { timeZone } }),

  schedules: () => request<Schedule[]>('GET', `${API}/schedules`),
  createSchedule: (input: ScheduleInput) => request<Schedule>('POST', `${API}/schedules`, { json: input }),
  updateSchedule: (id: number, input: ScheduleInput) => request<Schedule>('PUT', `${API}/schedules/${id}`, { json: input }),
  deleteSchedule: (id: number) => request<void>('DELETE', `${API}/schedules/${id}`),
  grid: (id: number) => request<Grid>('GET', `${API}/schedules/${id}/grid`),
  saveReading: (id: number, date: string, slot: number, systolic: number, diastolic: number) =>
    request<void>('PUT', `${API}/schedules/${id}/readings`, { json: { date, slot, systolic, diastolic } }),
  deleteReading: (id: number, date: string, slot: number) =>
    request<void>('DELETE', `${API}/schedules/${id}/readings?date=${date}&slot=${slot}`),
  emailResults: (id: number, recipients: string[]) =>
    request<Schedule>('POST', `${API}/schedules/${id}/email-results`, { json: { recipients } }),
  remindersOff: (token: string) =>
    request<{ scheduleName: string }>('POST', `${API}/reminders/off`, { json: { token } }),
};
