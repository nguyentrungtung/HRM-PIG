import { Tag, Tooltip } from 'antd';
import type { DragEvent, ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { CalendarOccurrence } from '../api/useCalendarApi';
import { LAYER_META, vnTimeText, type DragPayload } from './calendarUtils';

export interface OccurrenceButtonProps {
  item: CalendarOccurrence;
  sourceDateKey: string;
  draggable: boolean;
  isDragging?: boolean;
  onSelect: (item: CalendarOccurrence) => void;
  onDragStart?: (payload: DragPayload) => void;
  onDragEnd?: () => void;
}

export function OccurrenceButton({
  item,
  sourceDateKey,
  draggable,
  isDragging = false,
  onSelect,
  onDragStart,
  onDragEnd,
}: OccurrenceButtonProps): ReactElement {
  const { t } = useTranslation();
  const meta = LAYER_META[item.sourceType];
  const dragClass = draggable ? 'cursor-grab active:cursor-grabbing' : '';
  const opacityClass = isDragging ? 'opacity-50' : '';

  const handleDragStart = (event: DragEvent<HTMLButtonElement>): void => {
    event.stopPropagation();
    if (!draggable) {
      return;
    }
    event.dataTransfer.effectAllowed = 'move';
    event.dataTransfer.setData('text/plain', item.occurrenceKey);
    onDragStart?.({ item, sourceDateKey });
  };

  const button = (
    <button
      type="button"
      draggable={draggable}
      onClick={(event) => {
        event.stopPropagation();
        onSelect(item);
      }}
      onDragStart={handleDragStart}
      onDragEnd={() => {
        onDragEnd?.();
      }}
      className={`flex w-full items-center gap-1 rounded px-1.5 py-0.5 text-left text-xs transition hover:bg-bg focus-visible:outline-2 focus-visible:outline-primary motion-reduce:transition-none ${dragClass} ${opacityClass}`}
    >
      <Tag color={meta.color}>{meta.tagLabel}</Tag>
      {!item.allDay && <span className="shrink-0 text-text-muted">{vnTimeText(item.startAt)}</span>}
      <span className="truncate font-medium text-text">{item.title}</span>
    </button>
  );

  if (item.sourceType === 'MEETING') {
    return <Tooltip title={t('calendar.drag.meetingReadOnly')}>{button}</Tooltip>;
  }
  return button;
}
