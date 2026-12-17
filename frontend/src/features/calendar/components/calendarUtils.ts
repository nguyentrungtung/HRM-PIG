import dayjs, { type Dayjs } from 'dayjs';
import type { CalendarOccurrence, EventSourceType } from '../api/useCalendarApi';

export type ViewMode = 'month' | 'week' | 'day';

const VN_DATE_FMT = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

const VN_TIME_FMT = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Ho_Chi_Minh',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
});

export interface LayerMeta {
  color: string;
  tagLabel: string;
}

export const LAYER_META: Record<EventSourceType, LayerMeta> = {
  COMPANY_EVENT: { color: '#1d4ed8', tagLabel: 'CT' },
  PERSONAL_EVENT: { color: '#6d28d9', tagLabel: 'CN' },
  MEETING: { color: '#0e7490', tagLabel: 'Họp' },
  LEAVE: { color: '#9a3412', tagLabel: 'Phép' },
  HOLIDAY: { color: '#b91c1c', tagLabel: 'Lễ' },
  BIRTHDAY: { color: '#9d174d', tagLabel: 'SN' },
  CONTRACT_EXPIRY: { color: '#78350f', tagLabel: 'HĐ' },
  DOCUMENT_EXPIRY: { color: '#0f766e', tagLabel: 'GT' },
};

export const BASE_LAYERS: readonly EventSourceType[] = [
  'COMPANY_EVENT',
  'PERSONAL_EVENT',
  'MEETING',
  'LEAVE',
  'HOLIDAY',
  'BIRTHDAY',
];

export function vnDateKey(iso: string): string {
  return VN_DATE_FMT.format(new Date(iso));
}

export function vnTimeText(iso: string): string {
  return VN_TIME_FMT.format(new Date(iso));
}

export function toVnIsoInstant(date: Dayjs, time: Dayjs, isEndAllDay: boolean): string {
  const datePart = date.format('YYYY-MM-DD');
  const timePart = isEndAllDay ? '23:59:59' : `${time.format('HH:mm')}:00`;
  return new Date(`${datePart}T${timePart}+07:00`).toISOString();
}

export function mondayOnOrBefore(date: Dayjs): Dayjs {
  const isoDay = date.day() === 0 ? 7 : date.day();
  return date.subtract(isoDay - 1, 'day').startOf('day');
}

export function getVisibleRange(
  anchor: Dayjs,
  mode: ViewMode,
): { from: string; to: string; days: Dayjs[] } {
  if (mode === 'day') {
    const day = anchor.startOf('day');
    const iso = day.format('YYYY-MM-DD');
    return { from: iso, to: iso, days: [day] };
  }
  if (mode === 'week') {
    const start = mondayOnOrBefore(anchor);
    const days = Array.from({ length: 7 }, (_, i) => start.add(i, 'day'));
    return {
      from: start.format('YYYY-MM-DD'),
      to: start.add(6, 'day').format('YYYY-MM-DD'),
      days,
    };
  }
  const monthStart = anchor.startOf('month');
  const monthEnd = anchor.endOf('month');
  const gridStart = mondayOnOrBefore(monthStart);
  const endIsoDay = monthEnd.day() === 0 ? 7 : monthEnd.day();
  const gridEnd = monthEnd.add(7 - endIsoDay, 'day').startOf('day');
  const count = gridEnd.diff(gridStart, 'day') + 1;
  const days = Array.from({ length: count }, (_, i) => gridStart.add(i, 'day'));
  return {
    from: gridStart.format('YYYY-MM-DD'),
    to: gridEnd.format('YYYY-MM-DD'),
    days,
  };
}

export function shiftAnchor(anchor: Dayjs, mode: ViewMode, delta: -1 | 1): Dayjs {
  if (mode === 'day') {
    return anchor.add(delta, 'day');
  }
  if (mode === 'week') {
    return anchor.add(delta * 7, 'day');
  }
  return anchor.add(delta, 'month');
}

export function groupByDay(
  items: readonly CalendarOccurrence[],
  days: readonly Dayjs[],
): Map<string, CalendarOccurrence[]> {
  const map = new Map<string, CalendarOccurrence[]>();
  for (const d of days) {
    map.set(d.format('YYYY-MM-DD'), []);
  }
  for (const item of items) {
    const startKey = vnDateKey(item.startAt);
    const endKey = vnDateKey(item.endAt);
    for (const d of days) {
      const key = d.format('YYYY-MM-DD');
      if (key >= startKey && key <= endKey) {
        map.get(key)?.push(item);
      }
    }
  }
  return map;
}

export function formatPeriodHeading(anchor: Dayjs, mode: ViewMode): string {
  if (mode === 'day') {
    return anchor.format('DD/MM/YYYY');
  }
  if (mode === 'week') {
    const start = mondayOnOrBefore(anchor);
    const end = start.add(6, 'day');
    return `${start.format('DD/MM')} – ${end.format('DD/MM/YYYY')}`;
  }
  return anchor.format('MM/YYYY');
}

export function parseInitialDate(raw: string | null): Dayjs {
  if (!raw) {
    return dayjs().startOf('day');
  }
  const parsed = dayjs(raw);
  return parsed.isValid() ? parsed.startOf('day') : dayjs().startOf('day');
}
