// Working-day calendar for legal deadlines.
// DL 9/2022, art. 54: deadlines expressed in days are counted in working days.
// Holidays below are illustrative for the prototype (fixed national holidays plus
// estimated movable religious holidays). Confirm against the official list each year.

const FIXED = ["01-01", "03-03", "05-01", "05-20", "08-30", "11-01", "11-02", "11-12", "11-28", "12-07", "12-08", "12-25", "12-31"];

const MOVABLE = new Set([
  // Good Friday, Corpus Christi, Eid al-Fitr, Eid al-Adha (estimates)
  "2025-04-18", "2025-06-19", "2025-03-31", "2025-06-06",
  "2026-04-03", "2026-06-04", "2026-03-20", "2026-05-27",
  "2027-03-26", "2027-05-27", "2027-03-10", "2027-05-16",
]);

export const toISO = (d: Date) => {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
};

export const fromISO = (s: string) => {
  const [y, m, d] = s.slice(0, 10).split("-").map(Number);
  return new Date(y, m - 1, d);
};

export function isHoliday(d: Date) {
  const iso = toISO(d);
  return FIXED.includes(iso.slice(5)) || MOVABLE.has(iso);
}

export function isWorkingDay(d: Date) {
  const wd = d.getDay();
  return wd !== 0 && wd !== 6 && !isHoliday(d);
}

/** Date that falls `n` working days after `startISO` (the start day itself is not counted). */
export function addWorkingDays(startISO: string, n: number): string {
  const d = fromISO(startISO);
  let left = n;
  while (left > 0) {
    d.setDate(d.getDate() + 1);
    if (isWorkingDay(d)) left--;
  }
  return toISO(d);
}

/** Working days elapsed from `fromISO_` (exclusive) to `toISO_` (inclusive). Negative if reversed. */
export function workingDaysBetween(a: string, b: string): number {
  if (a === b) return 0;
  const sign = a < b ? 1 : -1;
  const [lo, hi] = sign === 1 ? [a, b] : [b, a];
  const d = fromISO(lo);
  const end = fromISO(hi);
  let n = 0;
  while (d < end) {
    d.setDate(d.getDate() + 1);
    if (isWorkingDay(d)) n++;
  }
  return n * sign;
}

export function addCalendarDays(iso: string, days: number) {
  const d = fromISO(iso);
  d.setDate(d.getDate() + days);
  return toISO(d);
}

export function addMonths(iso: string, months: number) {
  const d = fromISO(iso);
  d.setMonth(d.getMonth() + months);
  return toISO(d);
}

export function formatDate(iso: string | undefined, lang: string) {
  if (!iso) return "—";
  const locale = lang === "en" ? "en-GB" : "pt-PT";
  return fromISO(iso).toLocaleDateString(locale, { day: "2-digit", month: "short", year: "numeric" });
}

/** Date that falls `n` working days before `startISO`. */
export function subWorkingDays(startISO: string, n: number): string {
  const d = fromISO(startISO);
  let left = n;
  while (left > 0) {
    d.setDate(d.getDate() - 1);
    if (isWorkingDay(d)) left--;
  }
  return toISO(d);
}
