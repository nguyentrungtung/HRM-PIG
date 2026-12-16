import { LeftOutlined, PlusOutlined, RightOutlined } from '@ant-design/icons';
import { Alert, Button, Segmented, Skeleton, Space, Typography } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  calendarErrorKey,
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
  formatPeriodHeading,
  getVisibleRange,
  parseInitialDate,
  shiftAnchor,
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

function useCalendarMutations(
  companyId: string | undefined,
  editing: CalendarEventDetail | null,
  closeAfterSave: () => void,
  clearSelected: () => void,
) {
  const { t } = useTranslation();
  const notify = useNotify();
  const createEvent = useCreateCalendarEvent(companyId);
  const updateEvent = useUpdateCalendarEvent();
  const deleteEvent = useDeleteCalendarEvent();
  const submitLockRef = useRef(false);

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
            notify.success(t('calendar.done.update', { title: saved.title }));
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
        notify.success(t('calendar.done.create', { title: saved.title }));
        closeAfterSave();
      },
    });
  };

  const handleDelete = async (detail: CalendarEventDetail): Promise<void> => {
    await deleteEvent.mutateAsync(detail.id);
    notify.success(t('calendar.done.delete', { title: detail.title }));
    clearSelected();
  };

  return {
    handleSave,
    handleDelete,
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
  const canSeeContracts = can(me.data, companyId, 'EMPLOYEES:UPDATE');
  const canSeeDocuments = can(me.data, companyId, 'DOCUMENTS:UPDATE');

  const [mode, setMode] = useState<ViewMode>('month');
  const [anchor, setAnchor] = useState(() => parseInitialDate(searchParams.get('date')));
  const [formOpen, setFormOpen] = useState(false);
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
    },
    drawer.closeDrawer,
  );

  return {
    companyId,
    canCreateCompany,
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
    editing,
    setEditing,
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
  return (
    <>
      {state.feed.error && (
        <Alert
          type="error"
          showIcon
          className="mb-3"
          title={t(calendarErrorKey(state.feed.error))}
        />
      )}
      <CalendarGrid
        anchor={state.anchor}
        mode={state.mode}
        days={state.days}
        items={state.feed.data ?? []}
        onSelect={state.setSelected}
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
          state.setAnchor(dayjs().startOf('day'));
        }}
        onModeChange={state.setMode}
        onCreate={() => {
          state.setEditing(null);
          state.setFormOpen(true);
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
        anchorDate={state.anchor}
        canCreateCompany={state.canCreateCompany}
        editing={state.editing}
        pending={state.saving}
        submitError={state.submitError}
        onCancel={() => {
          state.setFormOpen(false);
          state.setEditing(null);
        }}
        onSubmit={state.handleSave}
      />
      <EventDetailDrawer
        selected={state.activeOccurrence}
        deleting={state.deleting}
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
