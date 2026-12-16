import { Button, Empty, Popconfirm, Space, Table, Tag, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { RoomBooking, RoomBookingStatus } from '../api/useMeetingRoomApi';
import { vnDateKey } from './calendarUtils';
import { vnTime } from './roomTime';

const STATUS_COLOR: Record<RoomBookingStatus, string> = {
  PENDING: 'gold',
  CONFIRMED: 'green',
  REJECTED: 'red',
  CANCELLED: 'default',
};

interface Actions {
  onEdit: (booking: RoomBooking) => void;
  onCancel: (booking: RoomBooking) => void;
}

interface MyRoomBookingsProps extends Actions {
  bookings: readonly RoomBooking[];
  loading: boolean;
}

function StatusCell({ booking }: { booking: RoomBooking }): ReactElement {
  const { t } = useTranslation();
  return (
    <Space orientation="vertical" size={0}>
      <Tag color={STATUS_COLOR[booking.status]}>{t(`meetingRoom.status.${booking.status}`)}</Tag>
      {booking.rejectionReason && (
        <span className="text-xs text-text-muted">
          {t('meetingRoom.reason', { reason: booking.rejectionReason })}
        </span>
      )}
    </Space>
  );
}

function ActionsCell({ booking, onEdit, onCancel }: Actions & { booking: RoomBooking }) {
  const { t } = useTranslation();
  if (!booking.editable) {
    return null;
  }
  return (
    <Space>
      <Button
        size="small"
        onClick={() => {
          onEdit(booking);
        }}
      >
        {t('meetingRoom.actions.edit')}
      </Button>
      <Popconfirm
        title={t('meetingRoom.cancelConfirm', { title: booking.title })}
        okText={t('meetingRoom.actions.cancelBooking')}
        cancelText={t('common.cancel')}
        onConfirm={() => {
          onCancel(booking);
        }}
      >
        <Button size="small" danger>
          {t('meetingRoom.actions.cancelBooking')}
        </Button>
      </Popconfirm>
    </Space>
  );
}

function columns(t: TFunction, actions: Actions): TableColumnsType<RoomBooking> {
  return [
    { title: t('meetingRoom.fields.title'), dataIndex: 'title' },
    { title: t('meetingRoom.fields.room'), dataIndex: 'roomName' },
    {
      title: t('meetingRoom.fields.time'),
      render: (_, b) => `${vnDateKey(b.startAt)} ${vnTime(b.startAt)}–${vnTime(b.endAt)}`,
    },
    { title: t('meetingRoom.fields.status'), render: (_, b) => <StatusCell booking={b} /> },
    { title: '', render: (_, b) => <ActionsCell booking={b} {...actions} /> },
  ];
}

/** The caller's bookings with status, rejection reason, edit and cancel (US-40, US-41, UC-24 A2). */
export function MyRoomBookings({
  bookings,
  loading,
  onEdit,
  onCancel,
}: MyRoomBookingsProps): ReactElement {
  const { t } = useTranslation();
  return (
    <Table<RoomBooking>
      rowKey="id"
      loading={loading}
      dataSource={[...bookings]}
      pagination={false}
      locale={{ emptyText: <Empty description={t('meetingRoom.emptyMine')} /> }}
      columns={columns(t, { onEdit, onCancel })}
    />
  );
}
