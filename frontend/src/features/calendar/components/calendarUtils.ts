import dayjs, { type Dayjs } from 'dayjs';
import type {
  CalendarEventDetail,
  CalendarEventRequest,
  CalendarOccurrence,
  EventSourceType,
} from '../api/useCalendarApi';

export type ViewMode = 'month' | 'week' | 'day';

export interface DraftSlot {
  date: Dayjs;
  startHour?: number;
  allDay?: boolean;
}

export interface DragPayload {
  item: CalendarOccurrence;
  sourceDateKey: string;
}

export interface MoveTarget {
  dateKey: string;
  hour?: number;
  allDay?: boolean;
}

export interface MovedSchedule {
  startAt: string;
  endAt: string;
  allDay: boolean;
  recurrenceUntil: string | null;
  changed: boolean;
}

export const TIME_GRID_HOURS: readonly number[] = Array.from({ length: 24 }, (_, hour) => hour);

const MS_PER_HOUR = 3_600_000;
const MS_PER_DAY = 86_400_000;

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

export function vnTodayKey(now: Date = new Date()): string {
  return VN_DATE_FMT.format(now);
}

export function vnTimeText(iso: string): string {
  return VN_TIME_FMT.format(new Date(iso));
}

export function vnHour(iso: string): number {
  const [hourPart] = vnTimeText(iso).split(':');
  return Number(hourPart ?? 0) % 24;
}

export function formatHourLabel(hour: number): string {
  return `${String(hour).padStart(2, '0')}:00`;
}

export function isAllDayBannerItem(item: CalendarOccurrence): boolean {
  return item.allDay || vnDateKey(item.startAt) !== vnDateKey(item.endAt);
}

export function canDragOccurrence(item: CalendarOccurrence, canUpdateCompany: boolean): boolean {
  if (!item.editable || item.eventId === null) {
    return false;
  }
  if (item.sourceType === 'PERSONAL_EVENT') {
    return true;
  }
  return item.sourceType === 'COMPANY_EVENT' && canUpdateCompany;
}

export function isNoOpMove(drag: DragPayload, target: MoveTarget): boolean {
  if (target.dateKey !== drag.sourceDateKey) {
    return false;
  }
  if (target.allDay) {
    return drag.item.allDay;
  }
  if (target.hour !== undefined) {
    return !drag.item.allDay && vnHour(drag.item.startAt) === target.hour;
  }
  return true;
}

function shiftDateKey(dateKey: string, deltaDays: number): string {
  return dayjs(dateKey).add(deltaDays, 'day').format('YYYY-MM-DD');
}

function shiftRecurrenceUntil(
  recurrenceUntil: string | null | undefined,
  deltaDays: number,
  newStartAt: string,
): string | null {
  if (!recurrenceUntil) {
    return null;
  }
  const shifted = shiftDateKey(recurrenceUntil, deltaDays);
  const newStartKey = vnDateKey(newStartAt);
  return shifted < newStartKey ? newStartKey : shifted;
}

function moveToAllDay(detail: CalendarEventDetail, deltaDays: number): MovedSchedule {
  const newStartKey = shiftDateKey(vnDateKey(detail.startAt), deltaDays);
  const newEndKey = shiftDateKey(vnDateKey(detail.endAt), deltaDays);
  const startAt = new Date(`${newStartKey}T00:00:00+07:00`).toISOString();
  const endAt = new Date(`${newEndKey}T23:59:59+07:00`).toISOString();
  return {
    startAt,
    endAt,
    allDay: true,
    recurrenceUntil: shiftRecurrenceUntil(detail.recurrenceUntil, deltaDays, startAt),
    changed: !detail.allDay || deltaDays !== 0,
  };
}

function moveAllDayToHour(
  detail: CalendarEventDetail,
  deltaDays: number,
  hour: number,
): MovedSchedule {
  const newStartKey = shiftDateKey(vnDateKey(detail.startAt), deltaDays);
  const startAt = new Date(`${newStartKey}T${formatHourLabel(hour)}:00+07:00`).toISOString();
  const endTime = hour >= 23 ? '23:59:00' : `${formatHourLabel(hour + 1)}:00`;
  const endAt = new Date(`${newStartKey}T${endTime}+07:00`).toISOString();
  return {
    startAt,
    endAt,
    allDay: false,
    recurrenceUntil: shiftRecurrenceUntil(detail.recurrenceUntil, deltaDays, startAt),
    changed: true,
  };
}

export function computeMovedSchedule(
  detail: CalendarEventDetail,
  drag: DragPayload,
  target: MoveTarget,
): MovedSchedule {
  const deltaDays = dayjs(target.dateKey).diff(dayjs(drag.sourceDateKey), 'day');
  if (target.allDay) {
    return moveToAllDay(detail, deltaDays);
  }
  if (target.hour !== undefined && detail.allDay) {
    return moveAllDayToHour(detail, deltaDays, target.hour);
  }
  const deltaHours = target.hour !== undefined ? target.hour - vnHour(drag.item.startAt) : 0;
  const deltaMs = deltaDays * MS_PER_DAY + deltaHours * MS_PER_HOUR;
  if (deltaMs === 0) {
    return {
      startAt: detail.startAt,
      endAt: detail.endAt,
      allDay: detail.allDay,
      recurrenceUntil: detail.recurrenceUntil ?? null,
      changed: false,
    };
  }
  const startAt = new Date(new Date(detail.startAt).getTime() + deltaMs).toISOString();
  const endAt = new Date(new Date(detail.endAt).getTime() + deltaMs).toISOString();
  return {
    startAt,
    endAt,
    allDay: detail.allDay,
    recurrenceUntil: shiftRecurrenceUntil(detail.recurrenceUntil, deltaDays, startAt),
    changed: true,
  };
}

export function buildMoveRequest(
  detail: CalendarEventDetail,
  moved: MovedSchedule,
): CalendarEventRequest {
  return {
    scope: detail.scope,
    title: detail.title,
    description: detail.description ?? null,
    location: detail.location ?? null,
    startAt: moved.startAt,
    endAt: moved.endAt,
    allDay: moved.allDay,
    recurrenceRule: detail.recurrenceRule,
    recurrenceUntil: moved.recurrenceUntil,
    remindMinutesBefore: detail.remindMinutesBefore ?? null,
    audienceType: detail.audienceType,
    unitIds: detail.units.map((u) => u.id),
    employeeIds: detail.employees.map((e) => e.id),
    version: detail.version,
  };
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
    return dayjs(vnTodayKey()).startOf('day');
  }
  const parsed = dayjs(raw);
  return parsed.isValid() ? parsed.startOf('day') : dayjs(vnTodayKey()).startOf('day');
}
