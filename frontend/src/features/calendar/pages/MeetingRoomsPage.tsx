import { LeftOutlined, PlusOutlined, RightOutlined } from '@ant-design/icons';
import { Alert, Button, DatePicker, Empty, Skeleton, Space, Tabs, Typography } from 'antd';
import dayjs from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT } from '../../../shared/ui/dates';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  meetingRoomErrorKey,
  useCancelRoomBooking,
  useMyRoomBookings,
  useRoomSchedule,
  useSaveRoomBooking,
  type RoomBooking,
  type RoomSchedule,
} from '../api/useMeetingRoomApi';
import { MeetingRoomCatalog } from '../components/MeetingRoomCatalog';
import { MyRoomBookings } from '../components/MyRoomBookings';
import { RoomBookingModal, type BookingDraft } from '../components/RoomBookingModal';
import { RoomScheduleGrid } from '../components/RoomScheduleGrid';
import { vnToday } from '../components/roomTime';

interface ModalState {
  draft: BookingDraft;
  editing: RoomBooking | null;
}

const ISO = 'YYYY-MM-DD';

function DayPicker({
  date,
  onChange,
}: {
  date: string;
  onChange: (date: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Space.Compact>
      <Button
        aria-label={t('meetingRoom.prevDay')}
        icon={<LeftOutlined />}
        onClick={() => {
          onChange(dayjs(date).subtract(1, 'day').format(ISO));
        }}
      />
      <DatePicker
        aria-label={t('meetingRoom.fields.date')}
        allowClear={false}
        format={DATE_FORMAT}
        value={dayjs(date)}
        onChange={(d: dayjs.Dayjs | null) => {
          if (d) {
            onChange(d.format(ISO));
          }
        }}
      />
      <Button
        aria-label={t('meetingRoom.nextDay')}
        icon={<RightOutlined />}
        onClick={() => {
          onChange(dayjs(date).add(1, 'day').format(ISO));
        }}
      />
    </Space.Compact>
  );
}

interface ScheduleTabProps {
  date: string;
  schedule: { data?: RoomSchedule; isLoading: boolean; error: Error | null };
  canManageRooms: boolean;
  onDateChange: (date: string) => void;
  onOpen: (draft: BookingDraft) => void;
  /** Set for CALENDAR:DELETE holders, who may cancel anyone's booking (Q3). */
  onCancelBooking?: (booking: { id: string; title: string }) => void;
}

function ScheduleBody({
  date,
  schedule,
  canManageRooms,
  onOpen,
  onCancelBooking,
}: Omit<ScheduleTabProps, 'onDateChange'>): ReactElement | null {
  const { t } = useTranslation();
  if (schedule.isLoading) {
    return <Skeleton active />;
  }
  if (schedule.error) {
    return <Alert type="error" showIcon title={t(meetingRoomErrorKey(schedule.error))} />;
  }
  if (!schedule.data) {
    return null;
  }
  if (schedule.data.rooms.length === 0) {
    return (
      <Empty
        description={t(canManageRooms ? 'meetingRoom.emptyRoomsManager' : 'meetingRoom.emptyRooms')}
      />
    );
  }
  return (
    <RoomScheduleGrid
      date={date}
      rooms={schedule.data.rooms}
      bookings={schedule.data.bookings}
      onPick={(roomId, start) => {
        onOpen({ roomId, date, start });
      }}
      onCancelBooking={onCancelBooking}
    />
  );
}

function ScheduleTab(props: ScheduleTabProps): ReactElement {
  const { t } = useTranslation();
  const { date, schedule, onDateChange, onOpen } = props;
  return (
    <>
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <DayPicker date={date} onChange={onDateChange} />
        <Button
          type="primary"
          icon={<PlusOutlined />}
          disabled={(schedule.data?.rooms.length ?? 0) === 0}
          onClick={() => {
            onOpen({ date });
          }}
        >
          {t('meetingRoom.actions.book')}
        </Button>
      </div>
      <ScheduleBody {...props} />
    </>
  );
}

function useBookingActions(companyId: string | undefined) {
  const notify = useNotify();
  const save = useSaveRoomBooking(companyId);
  const cancel = useCancelRoomBooking();
  const [modal, setModal] = useState<ModalState | null>(null);
  return {
    save,
    modal,
    open: (state: ModalState) => {
      save.reset();
      setModal(state);
    },
    close: () => {
      setModal(null);
    },
    submit: (body: Parameters<typeof save.mutate>[0]['body']) => {
      save.mutate(
        { id: modal?.editing?.id, body },
        {
          onSuccess: (saved) => {
            const key =
              saved.status === 'PENDING' ? 'meetingRoom.done.pending' : 'meetingRoom.done.booked';
            notify.success(key, { title: saved.title });
            setModal(null);
          },
        },
      );
    },
    cancel: (b: { id: string; title: string }) => {
      cancel.mutate(b.id, {
        onSuccess: () => {
          notify.success('meetingRoom.done.cancelled', { title: b.title });
        },
        onError: (e) => {
          notify.error(meetingRoomErrorKey(e));
        },
      });
    },
  };
}

function MyBookingsTab({
  companyId,
  actions,
  date,
}: {
  companyId: string | undefined;
  actions: ReturnType<typeof useBookingActions>;
  date: string;
}): ReactElement {
  const { t } = useTranslation();
  const mine = useMyRoomBookings(companyId);
  if (mine.error) {
    return <Alert type="error" showIcon title={t(meetingRoomErrorKey(mine.error))} />;
  }
  return (
    <MyRoomBookings
      bookings={mine.data ?? []}
      loading={mine.isLoading}
      onEdit={(b) => {
        actions.open({ draft: { date }, editing: b });
      }}
      onCancel={actions.cancel}
    />
  );
}

/** Meeting rooms (US-40, US-41, UC-24): day grid, my bookings, and the room catalogue. */
export function MeetingRoomsPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const me = useMe();
  const canManageRooms = can(me.data, companyId, 'CALENDAR:CREATE');
  const [date, setDate] = useState(() => vnToday());
  const schedule = useRoomSchedule(companyId, date);
  const actions = useBookingActions(companyId);
  const items = [
    {
      key: 'grid',
      label: t('meetingRoom.tabs.grid'),
      children: (
        <ScheduleTab
          date={date}
          schedule={schedule}
          canManageRooms={canManageRooms}
          onDateChange={setDate}
          onOpen={(draft) => {
            actions.open({ draft, editing: null });
          }}
          onCancelBooking={can(me.data, companyId, 'CALENDAR:DELETE') ? actions.cancel : undefined}
        />
      ),
    },
    {
      key: 'mine',
      label: t('meetingRoom.tabs.mine'),
      children: <MyBookingsTab companyId={companyId} actions={actions} date={date} />,
    },
    ...(canManageRooms
      ? [
          {
            key: 'rooms',
            label: t('meetingRoom.tabs.rooms'),
            children: <MeetingRoomCatalog companyId={companyId} />,
          },
        ]
      : []),
  ];
  return (
    <div>
      <Typography.Title level={3}>{t('meetingRoom.nav.title')}</Typography.Title>
      <Tabs items={items} />
      {actions.modal && (
        <RoomBookingModal
          open
          companyId={companyId}
          rooms={schedule.data?.rooms ?? []}
          draft={actions.modal.draft}
          editing={actions.modal.editing}
          pending={actions.save.isPending}
          submitError={actions.save.error}
          onCancel={actions.close}
          onSubmit={actions.submit}
        />
      )}
    </div>
  );
}
