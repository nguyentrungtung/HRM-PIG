import type { AttendanceSymbol, TimesheetDay } from '../../api/useTimesheet';

/** Colour family of a cell (TASK-036 §3 F): what HR should notice at a glance. */
export type Tone = 'work' | 'absent' | 'missing' | 'leave' | 'off' | 'outside';

const TONE_BY_CODE: Readonly<Record<string, Tone>> = {
  WORK: 'work',
  ABSENT: 'absent',
  MISSING_OUT: 'missing',
  MISSING_IN: 'missing',
  HOLIDAY: 'off',
  WEEKLY_OFF: 'off',
  OUTSIDE: 'outside',
};

/** Codes HR may set on a day by hand (AC17): the computed states plus every kind of absence. */
export const SETTABLE_CODES = ['WORK', 'ABSENT', 'MISSING_OUT', 'MISSING_IN'] as const;

/** Tailwind classes of each tone, from the theme tokens (light and dark follow the theme). */
export const TONE_CLASS: Readonly<Record<Tone, string>> = {
  work: 'bg-success/10 text-success',
  absent: 'bg-danger/10 text-danger',
  missing: 'bg-warning/15 text-warning',
  leave: 'bg-info/10 text-info',
  off: 'bg-text-muted/10 text-text-muted',
  outside: 'text-text-muted',
};

/** Code of each symbol the company shows, for the cell colour. */
export function codesBySymbol(legend: readonly AttendanceSymbol[]): Map<string, string> {
  return new Map(legend.map((item) => [item.symbol, item.code]));
}

/**
 * The tone of a cell. A combined symbol (`P/X`, `X/2`) takes the colour of its weakest part: missing data first, then
 * absence, then leave, then work.
 */
export function toneOf(day: TimesheetDay, codes: ReadonlyMap<string, string>): Tone {
  if (day.missingData) {
    return 'missing';
  }
  const parts = day.symbol.split('/').map((part) => codes.get(part));
  const tones = parts.map((code) =>
    code === undefined ? 'work' : (TONE_BY_CODE[code] ?? 'leave'),
  );
  for (const tone of ['missing', 'absent', 'leave', 'off', 'outside'] as const) {
    if (tones.includes(tone)) {
      return tone;
    }
  }
  return 'work';
}

/** Absence codes of the legend (every code that is not a computed state). */
export function absenceCodes(legend: readonly AttendanceSymbol[]): string[] {
  return legend.map((item) => item.code).filter((code) => !(code in TONE_BY_CODE));
}
