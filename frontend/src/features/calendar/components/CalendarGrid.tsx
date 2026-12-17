import { PlusOutlined } from '@ant-design/icons';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import type { CalendarOccurrence } from '../api/useCalendarApi';
import { CalendarTimeGrid } from './CalendarTimeGrid';
import {
  canDragOccurrence,
  groupByDay,
  vnTodayKey,
  type DraftSlot,
  type DragPayload,
  type MoveTarget,
  type ViewMode,
} from './calendarUtils';
import { OccurrenceButton } from './OccurrenceButton';
import { useCalendarDrag, type CalendarDragState } from './useCalendarDrag';

interface CalendarGridProps {
  anchor: Dayjs;
  mode: ViewMode;
  days: readonly Dayjs[];
  items: readonly CalendarOccurrence[];
  canUpdateCompany: boolean;
  moving: boolean;
  onSelect: (item: CalendarOccurrence) => void;
  onCreateSlot: (slot: DraftSlot) => void;
  onOpenDay: (day: Dayjs) => void;
  onMove: (payload: DragPayload, target: MoveTarget) => void;
}

const WEEKDAY_LABELS = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'] as const;

interface DayCellProps {
  day: Dayjs;
  anchor: Dayjs;
  todayKey: string;
  items: CalendarOccurrence[];
  canUpdateCompany: boolean;
  moving: boolean;
  drag: CalendarDragState;
  onSelect: (item: CalendarOccurrence) => void;
  onCreateSlot: (slot: DraftSlot) => void;
  onOpenDay: (day: Dayjs) => void;
}

function dayCellClass(isDrop: boolean, isToday: boolean, isOtherMonth: boolean): string {
  if (isDrop || isToday) {
    return 'bg-primary-bg ring-2 ring-inset ring-primary';
  }
  return isOtherMonth ? 'bg-bg text-text-muted hover:bg-surface' : 'bg-surface hover:bg-bg/60';
}

function DayCellHeader({
  day,
  isToday,
  isOtherMonth,
  onCreateSlot,
}: {
  day: Dayjs;
  isToday: boolean;
  isOtherMonth: boolean;
  onCreateSlot: (slot: DraftSlot) => void;
}): ReactElement {
  const { t } = useTranslation();
  const numClass = isToday
    ? 'inline-flex h-6 min-w-6 items-center justify-center rounded-full bg-primary px-1.5 font-bold text-on-primary'
    : isOtherMonth
      ? 'font-medium text-text-muted'
      : 'font-medium text-text';

  return (
    <div className="mb-1 flex flex-wrap items-center justify-between gap-1 text-xs">
      <span className="flex items-center gap-1.5">
        <span className={numClass}>{day.format('DD')}</span>
        {isToday && (
          <span className="rounded bg-primary px-1.5 py-0.5 text-xs font-semibold text-on-primary">
            {t('calendar.views.today')}
          </span>
        )}
      </span>
      <span
        onClick={(event) => {
          event.stopPropagation();
        }}
      >
        <IconButton
          label={t('calendar.actions.createOnDate', { date: day.format('DD/MM/YYYY') })}
          icon={<PlusOutlined />}
          onClick={() => {
            onCreateSlot({ date: day });
          }}
        />
      </span>
    </div>
  );
}

function DayCellItems({
  day,
  dateKey,
  items,
  canUpdateCompany,
  moving,
  drag,
  onSelect,
  onOpenDay,
}: {
  day: Dayjs;
  dateKey: string;
  items: CalendarOccurrence[];
  canUpdateCompany: boolean;
  moving: boolean;
  drag: CalendarDragState;
  onSelect: (item: CalendarOccurrence) => void;
  onOpenDay: (day: Dayjs) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="flex flex-col gap-1">
      {items.slice(0, 4).map((item) => (
        <OccurrenceButton
          key={item.occurrenceKey}
          item={item}
          sourceDateKey={dateKey}
          draggable={!moving && canDragOccurrence(item, canUpdateCompany)}
          isDragging={drag.draggingKey === item.occurrenceKey}
          onSelect={onSelect}
          onDragStart={drag.startDrag}
          onDragEnd={drag.endDrag}
        />
      ))}
      {items.length > 4 && (
        <button
          type="button"
          onClick={(event) => {
            event.stopPropagation();
            onOpenDay(day);
          }}
          className="px-1 text-left text-xs font-medium text-link hover:underline focus-visible:outline-2 focus-visible:outline-primary"
        >
          {t('calendar.moreCount', { count: items.length - 4 })}
        </button>
      )}
    </div>
  );
}

function DayCell({
  day,
  anchor,
  todayKey,
  items,
  canUpdateCompany,
  moving,
  drag,
  onSelect,
  onCreateSlot,
  onOpenDay,
}: DayCellProps): ReactElement {
  const key = day.format('YYYY-MM-DD');
  const isOtherMonth = day.month() !== anchor.month();
  const isToday = key === todayKey;
  const isDrop = drag.dropKey === key;

  return (
    <div
      data-date={key}
      data-today={isToday ? 'true' : undefined}
      aria-current={isToday ? 'date' : undefined}
      data-drop={isDrop ? 'target' : undefined}
      onClick={() => {
        if (!drag.justDraggedRef.current) {
          onCreateSlot({ date: day });
        }
      }}
      onDragOver={(event) => {
        drag.overTarget(event, key);
      }}
      onDrop={(event) => {
        drag.dropOnTarget(event, { dateKey: key });
      }}
      className={`min-h-24 p-2 transition motion-reduce:transition-none ${dayCellClass(isDrop, isToday, isOtherMonth)}`}
    >
      <DayCellHeader
        day={day}
        isToday={isToday}
        isOtherMonth={isOtherMonth}
        onCreateSlot={onCreateSlot}
      />
      <DayCellItems
        day={day}
        dateKey={key}
        items={items}
        canUpdateCompany={canUpdateCompany}
        moving={moving}
        drag={drag}
        onSelect={onSelect}
        onOpenDay={onOpenDay}
      />
    </div>
  );
}

function MonthGrid({
  anchor,
  days,
  todayKey,
  items,
  canUpdateCompany,
  moving,
  drag,
  onSelect,
  onCreateSlot,
  onOpenDay,
}: {
  anchor: Dayjs;
  days: readonly Dayjs[];
  todayKey: string;
  items: readonly CalendarOccurrence[];
  canUpdateCompany: boolean;
  moving: boolean;
  drag: CalendarDragState;
  onSelect: (item: CalendarOccurrence) => void;
  onCreateSlot: (slot: DraftSlot) => void;
  onOpenDay: (day: Dayjs) => void;
}): ReactElement {
  const byDay = groupByDay(items, days);
  return (
    <div
      onDragLeave={drag.leaveContainer}
      className="overflow-hidden rounded-md border border-border bg-surface"
    >
      <div className="hidden grid-cols-7 border-b border-border bg-bg sm:grid">
        {WEEKDAY_LABELS.map((label) => (
          <div key={label} className="px-2 py-2 text-center text-xs font-semibold text-text-muted">
            {label}
          </div>
        ))}
      </div>
      <div className="grid grid-cols-1 divide-y divide-border sm:grid-cols-7 sm:divide-x sm:divide-y">
        {days.map((day) => (
          <DayCell
            key={day.format('YYYY-MM-DD')}
            day={day}
            anchor={anchor}
            todayKey={todayKey}
            items={byDay.get(day.format('YYYY-MM-DD')) ?? []}
            canUpdateCompany={canUpdateCompany}
            moving={moving}
            drag={drag}
            onSelect={onSelect}
            onCreateSlot={onCreateSlot}
            onOpenDay={onOpenDay}
          />
        ))}
      </div>
    </div>
  );
}

export function CalendarGrid({
  anchor,
  mode,
  days,
  items,
  canUpdateCompany,
  moving,
  onSelect,
  onCreateSlot,
  onOpenDay,
  onMove,
}: CalendarGridProps): ReactElement {
  const { t } = useTranslation();
  const drag = useCalendarDrag(onMove);
  const todayKey = vnTodayKey();

  return (
    <>
      {items.length === 0 && (
        <div role="status" className="mb-2 text-xs text-text-muted">
          {t(mode === 'day' ? 'calendar.emptyDay' : 'calendar.empty')}
        </div>
      )}
      {mode === 'week' || mode === 'day' ? (
        <CalendarTimeGrid
          mode={mode}
          days={days}
          todayKey={todayKey}
          items={items}
          canUpdateCompany={canUpdateCompany}
          moving={moving}
          drag={drag}
          onSelect={onSelect}
          onCreateSlot={onCreateSlot}
        />
      ) : (
        <MonthGrid
          anchor={anchor}
          days={days}
          todayKey={todayKey}
          items={items}
          canUpdateCompany={canUpdateCompany}
          moving={moving}
          drag={drag}
          onSelect={onSelect}
          onCreateSlot={onCreateSlot}
          onOpenDay={onOpenDay}
        />
      )}
    </>
  );
}
