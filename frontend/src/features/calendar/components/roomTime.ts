import { vnTimeText } from './calendarUtils';

export const DAY_START_HOUR = 7;
export const DAY_END_HOUR = 20;
export const STEP_MINUTES = 15;

/** "HH:mm" labels every 15 minutes from 07:00 to 20:00 inclusive. */
export const TIME_OPTIONS: readonly string[] = (() => {
  const out: string[] = [];
  for (let m = DAY_START_HOUR * 60; m <= DAY_END_HOUR * 60; m += STEP_MINUTES) {
    out.push(`${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`);
  }
  return out;
})();

/** Slot start labels of the grid (07:00 … 19:45). */
export const SLOT_STARTS: readonly string[] = TIME_OPTIONS.slice(0, -1);

/** ISO instant of `date` (YYYY-MM-DD) at `time` (HH:mm) in Vietnam time. */
export function vnInstant(date: string, time: string): string {
  return new Date(`${date}T${time}:00+07:00`).toISOString();
}

/** "HH:mm" of an instant in Vietnam time. */
export function vnTime(iso: string): string {
  return vnTimeText(iso);
}

/** Index of the slot holding `iso`, clamped into the grid. */
export function slotIndex(date: string, iso: string): number {
  const dayStart = new Date(`${date}T${SLOT_STARTS[0] ?? '07:00'}:00+07:00`).getTime();
  const idx = Math.round((new Date(iso).getTime() - dayStart) / (STEP_MINUTES * 60_000));
  return Math.min(Math.max(idx, 0), SLOT_STARTS.length);
}
