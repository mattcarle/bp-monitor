const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const two = (n: number) => String(n).padStart(2, '0');

function parts(iso: string): [number, number, number] {
  const [y, m, d] = iso.split('-').map(Number);
  return [y, m, d];
}

/** Today's date (yyyy-mm-dd) on the user's device. */
export function todayIso(): string {
  const now = new Date();
  return `${now.getFullYear()}-${two(now.getMonth() + 1)}-${two(now.getDate())}`;
}

export function addDays(iso: string, days: number): string {
  const [y, m, d] = parts(iso);
  const date = new Date(y, m - 1, d + days);
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`;
}

/** Days from `from` to `to` (to - from). */
export function daysBetween(from: string, to: string): number {
  const [fy, fm, fd] = parts(from);
  const [ty, tm, td] = parts(to);
  return Math.round((Date.UTC(ty, tm - 1, td) - Date.UTC(fy, fm - 1, fd)) / 86_400_000);
}

/** The date shown in the date pickers, with its day of the week: "Thu 17 Dec 2026". */
export function pickerDate(iso: string): string {
  if (!iso) return 'Select date';
  const [y, m, d] = parts(iso);
  return `${WEEKDAYS[new Date(y, m - 1, d).getDay()]} ${d} ${MONTHS[m - 1]} ${y}`;
}

/** The short table format: "Thu 17-Dec-26". */
export function tableDate(iso: string): string {
  const [y, m, d] = parts(iso);
  return `${WEEKDAYS[new Date(y, m - 1, d).getDay()]} ${two(d)}-${MONTHS[m - 1]}-${two(y % 100)}`;
}

/** "17 Dec 2026" */
export function longDate(iso: string): string {
  const [y, m, d] = parts(iso);
  return `${d} ${MONTHS[m - 1]} ${y}`;
}

/** When something happened, from an ISO instant, on the user's device: "17 Dec 08:12". */
export function timestamp(instant: string): string {
  const date = new Date(instant);
  return `${date.getDate()} ${MONTHS[date.getMonth()]} ${two(date.getHours())}:${two(date.getMinutes())}`;
}

/** "17 Dec 2026 14:05" */
export function timestampWithYear(instant: string): string {
  const date = new Date(instant);
  return `${date.getDate()} ${MONTHS[date.getMonth()]} ${date.getFullYear()} ${two(date.getHours())}:${two(date.getMinutes())}`;
}

/**
 * Sensible default reading times for n readings a day: spread over the waking day, 08:00 to 20:00 (one reading is
 * at 08:00), on a 15-minute grid. Two readings give morning and evening; three give 08:00, 14:00 and 20:00.
 */
export function defaultTimes(n: number): string[] {
  if (n <= 1) return ['08:00'];
  const first = 8 * 60;
  const last = 20 * 60;
  const times: string[] = [];
  for (let i = 0; i < n; i++) {
    const minutes = Math.round((first + ((last - first) * i) / (n - 1)) / 15) * 15;
    times.push(`${two(Math.floor(minutes / 60))}:${two(minutes % 60)}`);
  }
  return times;
}
