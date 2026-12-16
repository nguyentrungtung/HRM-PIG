import { Empty, Tag } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { CalendarOccurrence } from '../api/useCalendarApi';
import { groupByDay, LAYER_META, vnTimeText, type ViewMode } from './calendarUtils';

interface CalendarGridProps {
  anchor: Dayjs;
  mode: ViewMode;
  days: readonly Dayjs[];
  items: readonly CalendarOccurrence[];
  onSelect: (item: CalendarOccurrence) => void;
}

const WEEKDAY_LABELS = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'] as const;

function OccurrenceButton({
  item,
  onSelect,
}: {
  item: CalendarOccurrence;
  onSelect: (item: CalendarOccurrence) => void;
}): ReactElement {
  const meta = LAYER_META[item.sourceType];
  return (
    <button
      type="button"
      onClick={() => {
        onSelect(item);
      }}
      className="flex w-full items-center gap-1 rounded px-1.5 py-0.5 text-left text-xs transition hover:bg-bg focus-visible:outline-2 focus-visible:outline-primary"
    >
      <Tag color={meta.color}>{meta.tagLabel}</Tag>
      {!item.allDay && <span className="shrink-0 text-text-muted">{vnTimeText(item.startAt)}</span>}
      <span className="truncate font-medium text-text">{item.title}</span>
    </button>
  );
}

interface DayViewProps {
  day: Dayjs;
  items: CalendarOccurrence[];
  onSelect: (item: CalendarOccurrence) => void;
}

function DayView({ day, items, onSelect }: DayViewProps): ReactElement {
  return (
    <div className="rounded-md border border-border bg-surface p-4">
      <div className="mb-3 text-sm font-semibold text-text">{day.format('dddd, DD/MM/YYYY')}</div>
      <div className="flex flex-col gap-2">
        {items.map((item) => (
          <OccurrenceButton key={item.occurrenceKey} item={item} onSelect={onSelect} />
        ))}
      </div>
    </div>
  );
}

interface DayCellProps {
  day: Dayjs;
  anchor: Dayjs;
  mode: ViewMode;
  todayKey: string;
  items: CalendarOccurrence[];
  onSelect: (item: CalendarOccurrence) => void;
}

function DayCell({ day, anchor, mode, todayKey, items, onSelect }: DayCellProps): ReactElement {
  const { t } = useTranslation();
  const key = day.format('YYYY-MM-DD');
  const isOtherMonth = mode === 'month' && day.month() !== anchor.month();
  const isToday = key === todayKey;

  return (
    <div className={`min-h-24 p-2 ${isOtherMonth ? 'bg-bg text-text-muted' : 'bg-surface'}`}>
      <div className="mb-1 flex items-center justify-between text-xs">
        <span className={isToday ? 'font-bold text-link' : 'font-medium text-text'}>
          {mode === 'week' ? day.format('ddd DD/MM') : day.format('DD')}
        </span>
      </div>
      <div className="flex flex-col gap-1">
        {items.slice(0, 4).map((item) => (
          <OccurrenceButton key={item.occurrenceKey} item={item} onSelect={onSelect} />
        ))}
        {items.length > 4 && (
          <span className="px-1 text-xs text-text-muted">
            {t('calendar.moreCount', { count: items.length - 4 })}
          </span>
        )}
      </div>
    </div>
  );
}

export function CalendarGrid({
  anchor,
  mode,
  days,
  items,
  onSelect,
}: CalendarGridProps): ReactElement {
  const { t } = useTranslation();
  const byDay = groupByDay(items, days);
  const todayKey = dayjs().format('YYYY-MM-DD');

  if (items.length === 0) {
    return (
      <div className="rounded-md border border-border bg-surface p-8">
        <Empty description={t(mode === 'day' ? 'calendar.emptyDay' : 'calendar.empty')} />
      </div>
    );
  }

  if (mode === 'day') {
    const day = days[0] ?? anchor;
    return (
      <DayView day={day} items={byDay.get(day.format('YYYY-MM-DD')) ?? []} onSelect={onSelect} />
    );
  }

  return (
    <div className="overflow-hidden rounded-md border border-border bg-surface">
      {mode === 'month' && (
        <div className="hidden grid-cols-7 border-b border-border bg-bg sm:grid">
          {WEEKDAY_LABELS.map((label) => (
            <div
              key={label}
              className="px-2 py-2 text-center text-xs font-semibold text-text-muted"
            >
              {label}
            </div>
          ))}
        </div>
      )}
      <div className="grid grid-cols-1 divide-y divide-border sm:grid-cols-7 sm:divide-x sm:divide-y">
        {days.map((day) => (
          <DayCell
            key={day.format('YYYY-MM-DD')}
            day={day}
            anchor={anchor}
            mode={mode}
            todayKey={todayKey}
            items={byDay.get(day.format('YYYY-MM-DD')) ?? []}
            onSelect={onSelect}
          />
        ))}
      </div>
    </div>
  );
}
