import type { Dayjs } from 'dayjs';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { CalendarOccurrence } from '../api/useCalendarApi';
import {
  canDragOccurrence,
  formatHourLabel,
  isAllDayBannerItem,
  TIME_GRID_HOURS,
  vnDateKey,
  vnHour,
  type DraftSlot,
} from './calendarUtils';
import { OccurrenceButton } from './OccurrenceButton';
import type { CalendarDragState } from './useCalendarDrag';

export interface CalendarTimeGridProps {
  mode: 'week' | 'day';
  days: readonly Dayjs[];
  todayKey: string;
  items: readonly CalendarOccurrence[];
  canUpdateCompany: boolean;
  moving: boolean;
  drag: CalendarDragState;
  onSelect: (item: CalendarOccurrence) => void;
  onCreateSlot: (slot: DraftSlot) => void;
}

interface PartitionedItems {
  allDayByDay: Map<string, CalendarOccurrence[]>;
  timedBySlot: Map<string, CalendarOccurrence[]>;
}

function appendBannerItem(
  allDayByDay: Map<string, CalendarOccurrence[]>,
  dayKeys: readonly string[],
  item: CalendarOccurrence,
): void {
  const startKey = vnDateKey(item.startAt);
  const endKey = vnDateKey(item.endAt);
  for (const key of dayKeys) {
    if (key >= startKey && key <= endKey) {
      allDayByDay.get(key)?.push(item);
    }
  }
}

function partitionItems(
  items: readonly CalendarOccurrence[],
  days: readonly Dayjs[],
): PartitionedItems {
  const allDayByDay = new Map<string, CalendarOccurrence[]>();
  const timedBySlot = new Map<string, CalendarOccurrence[]>();
  const dayKeys = days.map((d) => d.format('YYYY-MM-DD'));
  for (const key of dayKeys) {
    allDayByDay.set(key, []);
  }
  for (const item of items) {
    if (isAllDayBannerItem(item)) {
      appendBannerItem(allDayByDay, dayKeys, item);
      continue;
    }
    const slotKey = `${vnDateKey(item.startAt)}:${String(vnHour(item.startAt))}`;
    const bucket = timedBySlot.get(slotKey) ?? [];
    bucket.push(item);
    timedBySlot.set(slotKey, bucket);
  }
  return { allDayByDay, timedBySlot };
}

function slotSurfaceClass(isDrop: boolean, isToday: boolean): string {
  if (isDrop) {
    return 'bg-primary-bg ring-2 ring-inset ring-primary';
  }
  return isToday ? 'bg-primary-bg' : 'bg-surface';
}

function TimeGridHeader({
  mode,
  days,
  todayKey,
  gridCols,
}: {
  mode: 'week' | 'day';
  days: readonly Dayjs[];
  todayKey: string;
  gridCols: string;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className={`grid border-b border-border bg-bg ${gridCols}`}>
      <div className="border-r border-border px-1.5 py-2 text-xs text-text-muted" />
      {days.map((day) => {
        const key = day.format('YYYY-MM-DD');
        const isToday = key === todayKey;
        const label = mode === 'day' ? day.format('dddd, DD/MM/YYYY') : day.format('ddd DD/MM');
        return (
          <div
            key={key}
            data-date={key}
            data-today={isToday ? 'true' : undefined}
            aria-current={isToday ? 'date' : undefined}
            className={`flex flex-wrap items-center gap-1.5 border-r border-border px-2 py-2 text-xs last:border-r-0 ${
              isToday ? 'bg-primary-bg ring-2 ring-inset ring-primary' : ''
            }`}
          >
            <span
              className={
                isToday
                  ? 'inline-flex items-center rounded-full bg-primary px-2 py-0.5 font-bold text-on-primary'
                  : 'font-semibold text-text'
              }
            >
              {label}
            </span>
            {isToday && (
              <span className="rounded bg-primary px-1.5 py-0.5 text-xs font-semibold text-on-primary">
                {t('calendar.views.today')}
              </span>
            )}
          </div>
        );
      })}
    </div>
  );
}

interface SlotCellShared {
  canUpdateCompany: boolean;
  moving: boolean;
  drag: CalendarDragState;
  onSelect: (item: CalendarOccurrence) => void;
  onCreateSlot: (slot: DraftSlot) => void;
}

function AllDayCell({
  day,
  todayKey,
  items,
  shared,
}: {
  day: Dayjs;
  todayKey: string;
  items: readonly CalendarOccurrence[];
  shared: SlotCellShared;
}): ReactElement {
  const { t } = useTranslation();
  const key = day.format('YYYY-MM-DD');
  const targetKey = `${key}:allday`;
  const isDrop = shared.drag.dropKey === targetKey;

  return (
    <div
      data-date={key}
      data-allday="true"
      data-drop={isDrop ? 'target' : undefined}
      onDragOver={(event) => {
        shared.drag.overTarget(event, targetKey);
      }}
      onDrop={(event) => {
        shared.drag.dropOnTarget(event, { dateKey: key, allDay: true });
      }}
      className={`flex min-h-10 flex-col gap-1 border-r border-border p-1 transition last:border-r-0 motion-reduce:transition-none ${slotSurfaceClass(isDrop, key === todayKey)}`}
    >
      {items.map((item) => (
        <OccurrenceButton
          key={item.occurrenceKey}
          item={item}
          sourceDateKey={key}
          draggable={!shared.moving && canDragOccurrence(item, shared.canUpdateCompany)}
          isDragging={shared.drag.draggingKey === item.occurrenceKey}
          onSelect={shared.onSelect}
          onDragStart={shared.drag.startDrag}
          onDragEnd={shared.drag.endDrag}
        />
      ))}
      <button
        type="button"
        aria-label={t('calendar.actions.createAllDay', { date: day.format('DD/MM/YYYY') })}
        onClick={() => {
          if (!shared.drag.justDraggedRef.current) {
            shared.onCreateSlot({ date: day, allDay: true });
          }
        }}
        className="min-h-6 w-full flex-1 rounded transition hover:bg-bg focus-visible:outline-2 focus-visible:outline-primary motion-reduce:transition-none"
      />
    </div>
  );
}

function AllDayRow({
  days,
  todayKey,
  gridCols,
  allDayByDay,
  shared,
}: {
  days: readonly Dayjs[];
  todayKey: string;
  gridCols: string;
  allDayByDay: Map<string, CalendarOccurrence[]>;
  shared: SlotCellShared;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className={`grid border-b border-border ${gridCols}`}>
      <div className="border-r border-border bg-bg px-1.5 py-1.5 text-right text-xs font-medium text-text-muted">
        {t('calendar.fields.allDay')}
      </div>
      {days.map((day) => {
        const key = day.format('YYYY-MM-DD');
        return (
          <AllDayCell
            key={key}
            day={day}
            todayKey={todayKey}
            items={allDayByDay.get(key) ?? []}
            shared={shared}
          />
        );
      })}
    </div>
  );
}

function HourCell({
  day,
  hour,
  timeText,
  todayKey,
  items,
  shared,
}: {
  day: Dayjs;
  hour: number;
  timeText: string;
  todayKey: string;
  items: readonly CalendarOccurrence[];
  shared: SlotCellShared;
}): ReactElement {
  const { t } = useTranslation();
  const key = day.format('YYYY-MM-DD');
  const targetKey = `${key}:${String(hour)}`;
  const isDrop = shared.drag.dropKey === targetKey;

  return (
    <div
      data-date={key}
      data-hour={hour}
      data-drop={isDrop ? 'target' : undefined}
      onDragOver={(event) => {
        shared.drag.overTarget(event, targetKey);
      }}
      onDrop={(event) => {
        shared.drag.dropOnTarget(event, { dateKey: key, hour });
      }}
      className={`flex min-h-12 flex-col gap-1 border-r border-border p-1 transition last:border-r-0 motion-reduce:transition-none ${slotSurfaceClass(isDrop, key === todayKey)}`}
    >
      {items.map((item) => (
        <OccurrenceButton
          key={item.occurrenceKey}
          item={item}
          sourceDateKey={key}
          draggable={!shared.moving && canDragOccurrence(item, shared.canUpdateCompany)}
          isDragging={shared.drag.draggingKey === item.occurrenceKey}
          onSelect={shared.onSelect}
          onDragStart={shared.drag.startDrag}
          onDragEnd={shared.drag.endDrag}
        />
      ))}
      <button
        type="button"
        aria-label={t('calendar.actions.createAtSlot', {
          date: day.format('DD/MM/YYYY'),
          time: timeText,
        })}
        onClick={() => {
          if (!shared.drag.justDraggedRef.current) {
            shared.onCreateSlot({ date: day, startHour: hour, allDay: false });
          }
        }}
        className="min-h-6 w-full flex-1 rounded transition hover:bg-bg focus-visible:outline-2 focus-visible:outline-primary motion-reduce:transition-none"
      />
    </div>
  );
}

function HourRow({
  hour,
  days,
  todayKey,
  gridCols,
  timedBySlot,
  shared,
}: {
  hour: number;
  days: readonly Dayjs[];
  todayKey: string;
  gridCols: string;
  timedBySlot: Map<string, CalendarOccurrence[]>;
  shared: SlotCellShared;
}): ReactElement {
  const timeText = formatHourLabel(hour);
  return (
    <div data-hour-row={hour} className={`grid border-b border-border last:border-b-0 ${gridCols}`}>
      <div className="border-r border-border bg-bg px-1.5 py-1 text-right text-xs text-text-muted">
        {timeText}
      </div>
      {days.map((day) => {
        const slotKey = `${day.format('YYYY-MM-DD')}:${String(hour)}`;
        return (
          <HourCell
            key={slotKey}
            day={day}
            hour={hour}
            timeText={timeText}
            todayKey={todayKey}
            items={timedBySlot.get(slotKey) ?? []}
            shared={shared}
          />
        );
      })}
    </div>
  );
}

function useScrollToWorkday(mode: 'week' | 'day') {
  const scrollRef = useRef<HTMLDivElement | null>(null);
  useEffect(() => {
    const container = scrollRef.current;
    const row7 = container?.querySelector('[data-hour-row="7"]');
    if (container && row7 instanceof HTMLElement) {
      container.scrollTop = row7.offsetTop;
    }
  }, [mode]);
  return scrollRef;
}

export function CalendarTimeGrid({
  mode,
  days,
  todayKey,
  items,
  canUpdateCompany,
  moving,
  drag,
  onSelect,
  onCreateSlot,
}: CalendarTimeGridProps): ReactElement {
  const scrollRef = useScrollToWorkday(mode);
  const { allDayByDay, timedBySlot } = partitionItems(items, days);
  const gridCols =
    mode === 'day' ? 'grid-cols-[56px_1fr]' : 'grid-cols-[56px_repeat(7,minmax(0,1fr))]';
  const shared: SlotCellShared = { canUpdateCompany, moving, drag, onSelect, onCreateSlot };

  return (
    <div
      onDragLeave={drag.leaveContainer}
      className={
        mode === 'week'
          ? 'overflow-x-auto rounded-md border border-border bg-surface'
          : 'overflow-hidden rounded-md border border-border bg-surface'
      }
    >
      <div className={mode === 'week' ? 'min-w-[720px]' : ''}>
        <TimeGridHeader mode={mode} days={days} todayKey={todayKey} gridCols={gridCols} />
        <AllDayRow
          days={days}
          todayKey={todayKey}
          gridCols={gridCols}
          allDayByDay={allDayByDay}
          shared={shared}
        />
        <div ref={scrollRef} className="relative max-h-[65vh] overflow-y-auto">
          {TIME_GRID_HOURS.map((hour) => (
            <HourRow
              key={hour}
              hour={hour}
              days={days}
              todayKey={todayKey}
              gridCols={gridCols}
              timedBySlot={timedBySlot}
              shared={shared}
            />
          ))}
        </div>
      </div>
    </div>
  );
}
