import { Popconfirm, Tooltip } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { MeetingRoom, RoomScheduleBooking } from '../api/useMeetingRoomApi';
import { isPastSlot, SLOT_STARTS, slotIndex, vnTime } from './roomTime';

interface RoomScheduleGridProps {
  date: string;
  rooms: readonly MeetingRoom[];
  bookings: readonly RoomScheduleBooking[];
  onPick: (roomId: string, start: string) => void;
  /** Given to CALENDAR:DELETE holders: cancels someone else's booking from the grid. */
  onCancelBooking?: (booking: RoomScheduleBooking) => void;
}

interface Cell {
  id: string;
  span: number;
  booking?: RoomScheduleBooking;
  start: string;
}

function cellsOf(date: string, bookings: readonly RoomScheduleBooking[]): Cell[] {
  const cells: Cell[] = [];
  let i = 0;
  while (i < SLOT_STARTS.length) {
    const start = SLOT_STARTS[i] ?? '';
    const slot = i;
    const hit = bookings.find(
      (b) => slotIndex(date, b.startAt) <= slot && slotIndex(date, b.endAt) > slot,
    );
    if (hit) {
      const end = slotIndex(date, hit.endAt);
      cells.push({ id: hit.id, span: end - i, booking: hit, start });
      i = end;
    } else {
      cells.push({ id: `free-${start}`, span: 1, start });
      i += 1;
    }
  }
  return cells;
}

const PENDING_CLASS =
  'block w-full truncate rounded border border-dashed border-amber-600 bg-amber-50 px-1 py-1 text-left text-amber-900';
const CONFIRMED_CLASS = 'block w-full truncate rounded bg-blue-700 px-1 py-1 text-left text-white';

function BookedCell({
  booking,
  onCancel,
}: {
  booking: RoomScheduleBooking;
  onCancel?: (booking: RoomScheduleBooking) => void;
}): ReactElement {
  const { t } = useTranslation();
  const pending = booking.status === 'PENDING';
  const label = pending ? `${t('meetingRoom.status.PENDING')}: ${booking.title}` : booking.title;
  const className = pending ? PENDING_CLASS : CONFIRMED_CLASS;
  const tip = `${booking.title} · ${booking.bookerName} (${vnTime(booking.startAt)}–${vnTime(booking.endAt)})`;
  if (!onCancel || booking.mine) {
    return (
      <Tooltip title={tip}>
        <div data-testid="room-booking-cell" className={className}>
          {label}
        </div>
      </Tooltip>
    );
  }
  return (
    <Popconfirm
      title={t('meetingRoom.cancelConfirm', { title: booking.title })}
      okText={t('meetingRoom.actions.cancelBooking')}
      cancelText={t('common.cancel')}
      onConfirm={() => {
        onCancel(booking);
      }}
    >
      <Tooltip title={tip}>
        <button
          type="button"
          data-testid="room-booking-cell"
          className={className}
          aria-label={`${t('meetingRoom.actions.cancelBooking')}: ${booking.title}`}
        >
          {label}
        </button>
      </Tooltip>
    </Popconfirm>
  );
}

function FreeCell({
  date,
  room,
  start,
  onPick,
}: {
  date: string;
  room: MeetingRoom;
  start: string;
  onPick: (roomId: string, start: string) => void;
}): ReactElement {
  const { t } = useTranslation();
  const past = isPastSlot(date, start);
  return (
    <td
      className={
        past ? 'border-l border-border/40 bg-black/5 p-0' : 'border-l border-border/40 p-0'
      }
    >
      <button
        type="button"
        disabled={past}
        className="block h-8 w-full min-w-4 hover:bg-blue-50 focus:bg-blue-100 disabled:cursor-not-allowed disabled:hover:bg-transparent"
        aria-label={t('meetingRoom.grid.pick', { room: room.name, time: start })}
        onClick={() => {
          onPick(room.id, start);
        }}
      />
    </td>
  );
}

function GridHeader(): ReactElement {
  const { t } = useTranslation();
  const hours = SLOT_STARTS.filter((s) => s.endsWith(':00'));
  return (
    <thead>
      <tr>
        <th scope="col" className="sticky left-0 min-w-36 bg-surface px-2 py-1 text-left">
          {t('meetingRoom.fields.room')}
        </th>
        {hours.map((h) => (
          <th
            key={h}
            scope="col"
            colSpan={4}
            className="border-l border-border px-1 py-1 text-left font-medium text-text-muted"
          >
            {h}
          </th>
        ))}
      </tr>
    </thead>
  );
}

interface RoomRowProps {
  date: string;
  room: MeetingRoom;
  bookings: readonly RoomScheduleBooking[];
  onPick: (roomId: string, start: string) => void;
  onCancelBooking?: (booking: RoomScheduleBooking) => void;
}

function RoomRow({ date, room, bookings, onPick, onCancelBooking }: RoomRowProps): ReactElement {
  const { t } = useTranslation();
  return (
    <tr className="border-t border-border">
      <th scope="row" className="sticky left-0 bg-surface px-2 py-1 text-left font-medium">
        <div>{room.name}</div>
        <div className="font-normal text-text-muted">
          {t('meetingRoom.grid.capacity', { count: room.capacity })}
          {room.requiresApproval ? ` · ${t('meetingRoom.fields.requiresApproval')}` : ''}
        </div>
      </th>
      {cellsOf(date, bookings).map((cell) =>
        cell.booking ? (
          <td key={cell.id} colSpan={cell.span} className="p-0.5">
            <BookedCell booking={cell.booking} onCancel={onCancelBooking} />
          </td>
        ) : (
          <FreeCell key={cell.id} date={date} room={room} start={cell.start} onPick={onPick} />
        ),
      )}
    </tr>
  );
}

/** Day grid: rooms × 15-minute slots 07:00–20:00 (US-40); free cells open the booking form. */
export function RoomScheduleGrid({
  date,
  rooms,
  bookings,
  onPick,
  onCancelBooking,
}: RoomScheduleGridProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="overflow-x-auto rounded-md border border-border">
      <table className="w-full border-collapse text-xs" aria-label={t('meetingRoom.grid.label')}>
        <GridHeader />
        <tbody>
          {rooms.map((room) => (
            <RoomRow
              key={room.id}
              date={date}
              room={room}
              bookings={bookings.filter((b) => b.roomId === room.id)}
              onPick={onPick}
              onCancelBooking={onCancelBooking}
            />
          ))}
        </tbody>
      </table>
    </div>
  );
}
