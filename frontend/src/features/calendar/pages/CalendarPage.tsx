import { LeftOutlined, PlusOutlined, RightOutlined } from '@ant-design/icons';
import { Alert, Button, Segmented, Skeleton, Space, Typography } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  calendarErrorKey,
  fetchCalendarEvent,
  useCalendarEvents,
  useCreateCalendarEvent,
  useDeleteCalendarEvent,
  useUpdateCalendarEvent,
  type CalendarEventDetail,
  type CalendarEventRequest,
  type CalendarOccurrence,
  type EventSourceType,
} from '../api/useCalendarApi';
import { CalendarGrid } from '../components/CalendarGrid';
import { EventDetailDrawer } from '../components/EventDetailDrawer';
import { EventFormModal } from '../components/EventFormModal';
import { LayerToggleBar } from '../components/LayerToggleBar';
import {
  BASE_LAYERS,
  buildMoveRequest,
  computeMovedSchedule,
  formatHourLabel,
  formatPeriodHeading,
  getVisibleRange,
  isNoOpMove,
  parseInitialDate,
  shiftAnchor,
  vnTodayKey,
  type DraftSlot,
  type DragPayload,
  type MoveTarget,
  type ViewMode,
} from '../components/calendarUtils';

function defaultLayersForUser(
  canSeeContracts: boolean,
  canSeeDocuments: boolean,
): EventSourceType[] {
  const result = [...BASE_LAYERS];
  if (canSeeContracts) {
    result.push('CONTRACT_EXPIRY');
  }
  if (canSeeDocuments) {
    result.push('DOCUMENT_EXPIRY');
  }
  return result;
}

interface ToolbarProps {
  anchor: Dayjs;
  mode: ViewMode;
  onShift: (delta: -1 | 1) => void;
  onToday: () => void;
  onModeChange: (mode: ViewMode) => void;
  onCreate: () => void;
}

function CalendarToolbar({
  anchor,
  mode,
  onShift,
  onToday,
  onModeChange,
  onCreate,
}: ToolbarProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-2">
        <Typography.Title level={3} className="mb-0">
          {t('calendar.nav.title')}
        </Typography.Title>
        <span className="text-sm font-medium text-text-muted">
          {formatPeriodHeading(anchor, mode)}
        </span>
      </div>
      <Space wrap>
        <Space.Compact>
          <Button
            aria-label="Prev"
            icon={<LeftOutlined />}
            onClick={() => {
              onShift(-1);
            }}
          />
          <Button onClick={onToday}>{t('calendar.views.today')}</Button>
          <Button
            aria-label="Next"
            icon={<RightOutlined />}
            onClick={() => {
              onShift(1);
            }}
          />
        </Space.Compact>
        <Segmented<ViewMode>
          value={mode}
          options={[
            { label: t('calendar.views.day'), value: 'day' },
            { label: t('calendar.views.week'), value: 'week' },
            { label: t('calendar.views.month'), value: 'month' },
          ]}
          onChange={onModeChange}
        />
        <Button type="primary" icon={<PlusOutlined />} onClick={onCreate}>
          {t('calendar.actions.create')}
        </Button>
      </Space>
    </div>
  );
}

function formatMoveTargetLabel(target: MoveTarget, allDayLabel: string): string {
  const dateText = dayjs(target.dateKey).format('DD/MM/YYYY');
  if (target.allDay) {
    return `${dateText} (${allDayLabel.toLowerCase()})`;
  }
  if (target.hour !== undefined) {
    return `${dateText} ${formatHourLabel(target.hour)}`;
  }
  return dateText;
}

async function commitMovedEvent(
  eventId: string,
  drag: DragPayload,
  target: MoveTarget,
  updateEvent: ReturnType<typeof useUpdateCalendarEvent>,
): Promise<{ status: 'moved' | 'unchanged'; title: string }> {
  const detail = await fetchCalendarEvent(eventId);
  const moved = computeMovedSchedule(detail, drag, target);
  if (!moved.changed) {
    return { status: 'unchanged', title: detail.title };
  }
  const saved = await updateEvent.mutateAsync({
    id: detail.id,
    body: buildMoveRequest(detail, moved),
  });
  return { status: 'moved', title: saved.title };
}

function useMoveEvent(
  updateEvent: ReturnType<typeof useUpdateCalendarEvent>,
  clearSelected: () => void,
) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const moveLockRef = useRef(false);
  const [moving, setMoving] = useState(false);
  const [moveError, setMoveError] = useState<Error | null>(null);

  const executeMove = async (drag: DragPayload, target: MoveTarget): Promise<void> => {
    const eventId = drag.item.eventId;
    if (!eventId || moveLockRef.current) {
      return;
    }
    moveLockRef.current = true;
    setMoving(true);
    setMoveError(null);
    try {
      const outcome = await commitMovedEvent(eventId, drag, target, updateEvent);
      if (outcome.status === 'unchanged') {
        notify.info('calendar.drag.unchanged', { title: outcome.title });
      } else {
        notify.success('calendar.done.move', { title: outcome.title });
        clearSelected();
      }
    } catch (err) {
      setMoveError(err instanceof Error ? err : new Error('Move failed'));
    } finally {
      moveLockRef.current = false;
      setMoving(false);
    }
  };

  const handleMove = (drag: DragPayload, target: MoveTarget): void => {
    if (moveLockRef.current || updateEvent.isPending) {
      return;
    }
    if (isNoOpMove(drag, target)) {
      notify.info('calendar.drag.unchanged', { title: drag.item.title });
      return;
    }
    const targetText = formatMoveTargetLabel(target, t('calendar.fields.allDay'));
    const descriptionKey =
      drag.item.recurrenceRule !== 'NONE'
        ? 'calendar.drag.confirmRecurringDescription'
        : 'calendar.drag.confirmDescription';
    confirm({
      title: t('calendar.drag.confirmTitle', { title: drag.item.title, target: targetText }),
      description: t(descriptionKey),
      confirmText: t('calendar.drag.confirmAction'),
      tone: 'primary',
      onConfirm: () => executeMove(drag, target),
    });
  };

  return { handleMove, moving, moveError };
}

function useCalendarMutations(
  companyId: string | undefined,
  editing: CalendarEventDetail | null,
  closeAfterSave: () => void,
  clearSelected: () => void,
) {
  const notify = useNotify();
  const createEvent = useCreateCalendarEvent(companyId);
  const updateEvent = useUpdateCalendarEvent();
  const deleteEvent = useDeleteCalendarEvent();
  const submitLockRef = useRef(false);
  const move = useMoveEvent(updateEvent, clearSelected);

  const handleSave = (body: CalendarEventRequest): void => {
    if (createEvent.isPending || updateEvent.isPending || submitLockRef.current) {
      return;
    }
    submitLockRef.current = true;
    const unlock = (): void => {
      submitLockRef.current = false;
    };
    if (editing) {
      updateEvent.mutate(
        { id: editing.id, body },
        {
          onSettled: unlock,
          onSuccess: (saved) => {
            notify.success('calendar.done.update', { title: saved.title });
            closeAfterSave();
            clearSelected();
          },
        },
      );
      return;
    }
    createEvent.mutate(body, {
      onSettled: unlock,
      onSuccess: (saved) => {
        notify.success('calendar.done.create', { title: saved.title });
        closeAfterSave();
      },
    });
  };

  const handleDelete = async (detail: CalendarEventDetail): Promise<void> => {
    await deleteEvent.mutateAsync(detail.id);
    notify.success('calendar.done.delete', { title: detail.title });
    clearSelected();
  };

  return {
    handleSave,
    handleDelete,
    ...move,
    saving: createEvent.isPending || updateEvent.isPending,
    submitError: createEvent.error ?? updateEvent.error,
    deleting: deleteEvent.isPending,
  };
}

function useLayerFilter(canSeeContracts: boolean, canSeeDocuments: boolean) {
  const [customLayers, setCustomLayers] = useState<EventSourceType[] | null>(null);
  const layers = customLayers ?? defaultLayersForUser(canSeeContracts, canSeeDocuments);
  const toggleLayer = (layer: EventSourceType): void => {
    setCustomLayers((prev) => {
      const current = prev ?? defaultLayersForUser(canSeeContracts, canSeeDocuments);
      return current.includes(layer)
        ? current.filter((item) => item !== layer)
        : [...current, layer];
    });
  };
  return { layers, toggleLayer };
}

function useDrawerSelection(
  feed: CalendarOccurrence[] | undefined,
  searchParams: URLSearchParams,
  setSearchParams: ReturnType<typeof useSearchParams>[1],
) {
  const [selected, setSelected] = useState<CalendarOccurrence | null>(null);
  const targetEventId = searchParams.get('eventId');
  const linkedOccurrence = targetEventId
    ? (feed?.find((o) => o.eventId === targetEventId) ?? null)
    : null;
  const closeDrawer = (): void => {
    setSelected(null);
    if (targetEventId) {
      const next = new URLSearchParams(searchParams);
      next.delete('eventId');
      setSearchParams(next, { replace: true });
    }
  };
  return { activeOccurrence: selected ?? linkedOccurrence, setSelected, closeDrawer };
}

function useCalendarController() {
  const [searchParams, setSearchParams] = useSearchParams();
  const { companyId } = useWorkingCompany();
  const me = useMe();

  const canCreateCompany = can(me.data, companyId, 'CALENDAR:CREATE');
  const canUpdateCompany = can(me.data, companyId, 'CALENDAR:UPDATE');
  const canDeleteCompany = can(me.data, companyId, 'CALENDAR:DELETE');
  const canSeeContracts = can(me.data, companyId, 'EMPLOYEES:UPDATE');
  const canSeeDocuments = can(me.data, companyId, 'DOCUMENTS:UPDATE');

  const [mode, setMode] = useState<ViewMode>('month');
  const [anchor, setAnchor] = useState(() => parseInitialDate(searchParams.get('date')));
  const [formOpen, setFormOpen] = useState(false);
  const [draftSlot, setDraftSlot] = useState<DraftSlot | null>(null);
  const [editing, setEditing] = useState<CalendarEventDetail | null>(null);

  const { layers, toggleLayer } = useLayerFilter(canSeeContracts, canSeeDocuments);
  const { from, to, days } = getVisibleRange(anchor, mode);
  const feed = useCalendarEvents(companyId, from, to, layers);
  const drawer = useDrawerSelection(feed.data, searchParams, setSearchParams);
  const mutations = useCalendarMutations(
    companyId,
    editing,
    () => {
      setFormOpen(false);
      setEditing(null);
      setDraftSlot(null);
    },
    drawer.closeDrawer,
  );

  const openCreateSlot = (slot: DraftSlot): void => {
    setEditing(null);
    setDraftSlot(slot);
    setFormOpen(true);
  };

  return {
    companyId,
    canCreateCompany,
    canUpdateCompany,
    canDeleteCompany,
    canSeeContracts,
    canSeeDocuments,
    mode,
    setMode,
    anchor,
    setAnchor,
    layers,
    days,
    feed,
    formOpen,
    setFormOpen,
    draftSlot,
    setDraftSlot,
    editing,
    setEditing,
    openCreateSlot,
    toggleLayer,
    ...drawer,
    ...mutations,
  };
}

function CalendarBody({
  state,
}: {
  state: ReturnType<typeof useCalendarController>;
}): ReactElement {
  const { t } = useTranslation();
  if (state.feed.isLoading) {
    return <Skeleton active paragraph={{ rows: 6 }} />;
  }
  const activeError = state.feed.error ?? state.moveError;
  return (
    <>
      {activeError && (
        <Alert type="error" showIcon className="mb-3" title={t(calendarErrorKey(activeError))} />
      )}
      <CalendarGrid
        anchor={state.anchor}
        mode={state.mode}
        days={state.days}
        items={state.feed.data ?? []}
        canUpdateCompany={state.canUpdateCompany}
        moving={state.moving}
        onSelect={state.setSelected}
        onCreateSlot={state.openCreateSlot}
        onOpenDay={(day) => {
          state.setAnchor(day.startOf('day'));
          state.setMode('day');
        }}
        onMove={state.handleMove}
      />
    </>
  );
}

export function CalendarPage(): ReactElement {
  const state = useCalendarController();

  return (
    <section>
      <CalendarToolbar
        anchor={state.anchor}
        mode={state.mode}
        onShift={(delta) => {
          state.setAnchor((prev) => shiftAnchor(prev, state.mode, delta));
        }}
        onToday={() => {
          state.setAnchor(dayjs(vnTodayKey()).startOf('day'));
        }}
        onModeChange={state.setMode}
        onCreate={() => {
          state.openCreateSlot({ date: state.anchor });
        }}
      />
      <LayerToggleBar
        selected={state.layers}
        canSeeContracts={state.canSeeContracts}
        canSeeDocuments={state.canSeeDocuments}
        onToggle={state.toggleLayer}
      />
      <CalendarBody state={state} />
      <EventFormModal
        open={state.formOpen}
        companyId={state.companyId}
        initialSlot={state.draftSlot ?? { date: state.anchor }}
        canCreateCompany={state.canCreateCompany}
        editing={state.editing}
        pending={state.saving}
        submitError={state.submitError}
        onCancel={() => {
          state.setFormOpen(false);
          state.setEditing(null);
          state.setDraftSlot(null);
        }}
        onSubmit={state.handleSave}
      />
      <EventDetailDrawer
        selected={state.activeOccurrence}
        deleting={state.deleting}
        canUpdateCompany={state.canUpdateCompany}
        canDeleteCompany={state.canDeleteCompany}
        onClose={state.closeDrawer}
        onEdit={(detail) => {
          state.setEditing(detail);
          state.setFormOpen(true);
        }}
        onDelete={state.handleDelete}
      />
    </section>
  );
}
