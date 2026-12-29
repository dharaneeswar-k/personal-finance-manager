// Dates travel as plain YYYY-MM-DD text and are read as UTC, so the phone's own time zone never moves a day.
const read = (day: string) => new Date(`${day}T00:00:00Z`);
const show = (day: string, options: Intl.DateTimeFormatOptions) =>
  read(day).toLocaleDateString('en-GB', { timeZone: 'UTC', ...options });

/** Sunday, 27 December */
export const longDay = (day: string) =>
  `${show(day, { weekday: 'long' })}, ${show(day, { day: 'numeric', month: 'long' })}`;

/** 27 June 2026 */
export const fullDay = (day: string) => show(day, { day: 'numeric', month: 'long', year: 'numeric' });
/** 5 January */
export const dayMonth = (day: string) => show(day, { day: 'numeric', month: 'long' });
/** 5 Jan */
export const dayShort = (day: string) => show(day, { day: 'numeric', month: 'short' });
/** January 2027 */
export const monthName = (day: string) => show(day, { month: 'long', year: 'numeric' });
/** Jan */
export const monthShort = (day: string) => show(day, { month: 'short' });
/** Mon */
export const weekDay = (day: string) => show(day, { weekday: 'short' });
/** 5 Jan 2027 */
export const shortDay = (day: string) => show(day, { day: 'numeric', month: 'short', year: 'numeric' });

export const daysBetween = (from: string, to: string) => Math.round((read(to).getTime() - read(from).getTime()) / 86_400_000);

export function addDays(day: string, n: number): string {
  const d = read(day);
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}

/** 1st, 2nd, 3rd, 21st */
export const nth = (n: number) => `${n}${n > 10 && n < 14 ? 'th' : ['th', 'st', 'nd', 'rd'][n % 10] ?? 'th'}`;

/** yesterday, or 25 December: for the middle of a sentence */
export const sinceDay = (day: string, today: string) => (day === addDays(today, -1) ? 'yesterday' : dayName(day, today));

/** Today, Yesterday, 25 December, or 25 December 2025 in another year */
export function dayName(day: string, today: string): string {
  if (day === today) return 'Today';
  if (day === addDays(today, -1)) return 'Yesterday';
  return show(day, { day: 'numeric', month: 'long', ...(day.slice(0, 4) === today.slice(0, 4) ? {} : { year: 'numeric' }) });
}

/** 9:27 pm, in India */
export const timeIn = (instant: string) =>
  new Date(instant).toLocaleTimeString('en-GB', { timeZone: 'Asia/Kolkata', hour: 'numeric', minute: '2-digit', hour12: true });
export const dayOf = (instant: string) => indiaToday(Date.parse(instant));

const INDIA = 5.5 * 3600_000;
const DAY = 24 * 3600_000;
export const indiaToday = (now = Date.now()) => new Date(now + INDIA).toISOString().slice(0, 10);
export const untilIndiaMidnight = (now = Date.now()) => DAY - ((now + INDIA) % DAY);

/** The first time a day of the month comes from "from" on. The 31st is the last day of a short month. */
export function nextOnDay(day: number, from: string, today = from): string {
  const [year, month] = from.split('-').map(Number) as [number, number];
  for (let m = month; ; m++) {
    const last = new Date(Date.UTC(year, m, 0)).getUTCDate();
    const found = new Date(Date.UTC(year, m - 1, Math.min(day, last))).toISOString().slice(0, 10);
    if (found >= today) return found;
  }
}
