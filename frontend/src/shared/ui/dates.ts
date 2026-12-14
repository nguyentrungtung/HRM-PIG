import dayjs, { type Dayjs } from 'dayjs';

/** How dates are shown in every picker and table (Vietnamese day/month/year). */
export const DATE_FORMAT = 'DD/MM/YYYY';
/** How times of day are shown and typed (24 h). */
export const TIME_FORMAT = 'HH:mm';

/** A picker value as the API's `yyyy-MM-dd`; empty stays empty. */
export function toIsoDate(value: Dayjs | null | undefined): string | undefined {
  return value ? value.format('YYYY-MM-DD') : undefined;
}

/** An API `yyyy-MM-dd` as a picker value; empty stays empty. */
export function fromIsoDate(value: string | null | undefined): Dayjs | undefined {
  return value ? dayjs(value) : undefined;
}

/** A range picker value as the API's `yyyy-MM-dd/yyyy-MM-dd` (request DATE_RANGE fields). */
export function toIsoRange(
  value: [Dayjs | null, Dayjs | null] | null | undefined,
): string | undefined {
  const from = toIsoDate(value?.[0]);
  const to = toIsoDate(value?.[1]);
  return from && to ? `${from}/${to}` : undefined;
}

/** An API time of day (`HH:mm` or `HH:mm:ss`) as a time picker value. */
export function fromTime(value: string | null | undefined): Dayjs | undefined {
  if (!value) {
    return undefined;
  }
  const [hour, minute] = value.split(':').map(Number);
  return dayjs()
    .hour(hour ?? 0)
    .minute(minute ?? 0)
    .second(0)
    .millisecond(0);
}

/** A time picker value as the API's `HH:mm`. */
export function toTime(value: Dayjs | null | undefined): string | undefined {
  return value ? value.format(TIME_FORMAT) : undefined;
}

/** An API date shown as DD/MM/YYYY in tables and details; empty shows a dash. */
export function formatDate(value: string | null | undefined): string {
  return value ? dayjs(value).format(DATE_FORMAT) : '—';
}
