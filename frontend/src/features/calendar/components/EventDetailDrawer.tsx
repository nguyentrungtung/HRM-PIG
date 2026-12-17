import { Alert, Button, Descriptions, Drawer, Skeleton, Space, Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import {
  calendarErrorKey,
  useCalendarEvent,
  type CalendarEventDetail,
  type CalendarOccurrence,
} from '../api/useCalendarApi';
import { LAYER_META, vnDateKey, vnTimeText } from './calendarUtils';

interface EventDetailDrawerProps {
  selected: CalendarOccurrence | null;
  deleting: boolean;
  canUpdateCompany: boolean;
  canDeleteCompany: boolean;
  onClose: () => void;
  onEdit: (detail: CalendarEventDetail) => void;
  onDelete: (detail: CalendarEventDetail) => Promise<void>;
}

function formatRangeText(item: CalendarOccurrence): string {
  const startDate = vnDateKey(item.startAt);
  const endDate = vnDateKey(item.endAt);
  if (item.allDay) {
    return startDate === endDate ? startDate : `${startDate} → ${endDate}`;
  }
  return `${startDate} ${vnTimeText(item.startAt)} → ${endDate} ${vnTimeText(item.endAt)}`;
}

function formatInvitees(detail: CalendarEventDetail, t: (key: string) => string): string {
  if (detail.audienceType === 'SELF') {
    return t('calendar.detail.personalOnly');
  }
  if (detail.audienceType === 'COMPANY') {
    return t('calendar.detail.allCompany');
  }
  return [...detail.units.map((u) => u.name), ...detail.employees.map((e) => e.name)]
    .filter(Boolean)
    .join(', ');
}

function DrawerActions({
  detail,
  deleting,
  canEdit,
  canDelete,
  onEdit,
  onDelete,
}: {
  detail: CalendarEventDetail;
  deleting: boolean;
  canEdit: boolean;
  canDelete: boolean;
  onEdit: (detail: CalendarEventDetail) => void;
  onDelete: (detail: CalendarEventDetail) => Promise<void>;
}): ReactElement | null {
  const { t } = useTranslation();
  const confirm = useConfirm();
  if (!canEdit && !canDelete) {
    return null;
  }
  return (
    <Space>
      {canEdit && (
        <Button
          onClick={() => {
            onEdit(detail);
          }}
        >
          {t('calendar.actions.edit')}
        </Button>
      )}
      {canDelete && (
        <Button
          danger
          loading={deleting}
          onClick={() => {
            confirm({
              title: t('calendar.detail.deleteConfirm', { title: detail.title }),
              description: t('calendar.detail.deleteDescription'),
              confirmText: t('common.delete'),
              tone: 'danger',
              onConfirm: () => onDelete(detail),
            });
          }}
        >
          {t('calendar.actions.delete')}
        </Button>
      )}
    </Space>
  );
}

function DetailDescriptions({
  selected,
  detail,
}: {
  selected: CalendarOccurrence;
  detail: CalendarEventDetail | undefined;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Descriptions column={1} bordered size="small">
      <Descriptions.Item label={t('calendar.fields.startAt')}>
        {formatRangeText(selected)}
      </Descriptions.Item>
      {selected.location && (
        <Descriptions.Item label={t('calendar.fields.location')}>
          {selected.location}
        </Descriptions.Item>
      )}
      {selected.description && (
        <Descriptions.Item label={t('calendar.fields.description')}>
          {selected.description}
        </Descriptions.Item>
      )}
      {selected.eventId === null && (
        <Descriptions.Item label={t('calendar.fields.scope')}>
          {t('calendar.detail.autoReadOnly')}
        </Descriptions.Item>
      )}
      {detail && (
        <>
          <Descriptions.Item label={t('calendar.fields.recurrence')}>
            {t(`calendar.recurrence.${detail.recurrenceRule}`)}
          </Descriptions.Item>
          <Descriptions.Item label={t('calendar.detail.invitees')}>
            {formatInvitees(detail, t)}
          </Descriptions.Item>
        </>
      )}
    </Descriptions>
  );
}

function DrawerBody({
  selected,
  detail,
  loading,
  error,
}: {
  selected: CalendarOccurrence | null;
  detail: CalendarEventDetail | undefined;
  loading: boolean;
  error: Error | null;
}): ReactElement | null {
  const { t } = useTranslation();
  if (!selected) {
    return null;
  }
  const meta = LAYER_META[selected.sourceType];
  return (
    <>
      <div className="mb-3 flex items-center gap-2">
        <Tag color={meta.color}>{meta.tagLabel}</Tag>
        <span>{t(`calendar.layers.${selected.sourceType}`)}</span>
      </div>
      {selected.eventId !== null && loading && <Skeleton active paragraph={{ rows: 4 }} />}
      {error && <Alert type="error" showIcon className="mb-3" title={t(calendarErrorKey(error))} />}
      <DetailDescriptions selected={selected} detail={detail} />
    </>
  );
}

function resolvePermissions(
  detail: CalendarEventDetail | undefined,
  canUpdateCompany: boolean,
  canDeleteCompany: boolean,
): { canEdit: boolean; canDelete: boolean } {
  if (!detail?.editable) {
    return { canEdit: false, canDelete: false };
  }
  const isPersonal = detail.scope === 'PERSONAL';
  return {
    canEdit: isPersonal || canUpdateCompany,
    canDelete: isPersonal || canDeleteCompany,
  };
}

export function EventDetailDrawer({
  selected,
  deleting,
  canUpdateCompany,
  canDeleteCompany,
  onClose,
  onEdit,
  onDelete,
}: EventDetailDrawerProps): ReactElement {
  const detailQuery = useCalendarEvent(selected?.eventId ?? undefined);
  const detail = detailQuery.data;
  const { canEdit, canDelete } = resolvePermissions(detail, canUpdateCompany, canDeleteCompany);

  return (
    <Drawer
      open={selected !== null}
      title={selected?.title ?? ''}
      onClose={onClose}
      extra={
        detail ? (
          <DrawerActions
            detail={detail}
            deleting={deleting}
            canEdit={canEdit}
            canDelete={canDelete}
            onEdit={onEdit}
            onDelete={onDelete}
          />
        ) : null
      }
    >
      <DrawerBody
        selected={selected}
        detail={detail}
        loading={detailQuery.isLoading}
        error={detailQuery.error}
      />
    </Drawer>
  );
}
