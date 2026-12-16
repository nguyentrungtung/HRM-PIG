import { Tooltip } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { MeetingRoom, RoomScheduleBooking } from '../api/useMeetingRoomApi';
import { SLOT_STARTS, slotIndex, vnTime } from './roomTime';

interface RoomScheduleGridProps {
  date: string;
  rooms: readonly MeetingRoom[];
  bookings: readonly RoomScheduleBooking[];
  onPick: (roomId: string, start: string) => void;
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

function BookedCell({ booking }: { booking: RoomScheduleBooking }): ReactElement {
  const { t } = useTranslation();
  const pending = booking.status === 'PENDING';
  return (
    <Tooltip
      title={`${booking.title} · ${booking.bookerName} (${vnTime(booking.startAt)}–${vnTime(booking.endAt)})`}
    >
      <div
        data-testid="room-booking-cell"
        className={
          pending
            ? 'truncate rounded border border-dashed border-amber-600 bg-amber-50 px-1 py-1 text-amber-900'
            : 'truncate rounded bg-blue-700 px-1 py-1 text-white'
        }
      >
        {pending ? `${t('meetingRoom.status.PENDING')}: ${booking.title}` : booking.title}
      </div>
    </Tooltip>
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
}

function RoomRow({ date, room, bookings, onPick }: RoomRowProps): ReactElement {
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
            <BookedCell booking={cell.booking} />
          </td>
        ) : (
          <td key={cell.id} className="border-l border-border/40 p-0">
            <button
              type="button"
              className="block h-8 w-full min-w-4 hover:bg-blue-50 focus:bg-blue-100"
              aria-label={t('meetingRoom.grid.pick', { room: room.name, time: cell.start })}
              onClick={() => {
                onPick(room.id, cell.start);
              }}
            />
          </td>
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
            />
          ))}
        </tbody>
      </table>
    </div>
  );
}
