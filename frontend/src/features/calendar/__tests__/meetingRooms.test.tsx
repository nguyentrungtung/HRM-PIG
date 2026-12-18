import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { MeetingRoom, RoomBooking, RoomSchedule } from '../api/useMeetingRoomApi';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
/** Tomorrow in Vietnam time, so every slot is bookable whenever the test runs. */
const DAY = new Date(Date.now() + 86_400_000).toLocaleDateString('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh',
});
const FLOW_TIMEOUT = 20_000;
const server = setupServer();

beforeAll(() => {
  server.listen();
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

const at = (time: string): string => new Date(`${DAY}T${time}:00+07:00`).toISOString();

const ROOM: MeetingRoom = {
  id: 'room-1',
  companyId: COMPANY_ID,
  name: 'Họp 1',
  capacity: 2,
  equipment: 'Máy chiếu',
  location: 'Tầng 3',
  requiresApproval: false,
  active: true,
  version: 0,
};

const SCHEDULE: RoomSchedule = {
  date: DAY,
  rooms: [ROOM],
  bookings: [
    {
      id: 'b-1',
      roomId: 'room-1',
      title: 'Giao ban',
      bookerName: 'Trần A',
      startAt: at('09:00'),
      endAt: at('10:00'),
      status: 'CONFIRMED',
      mine: false,
    },
  ],
};

function baseHandlers(permissions: string[]) {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'acc-1',
        email: 'user@hrm.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions }],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [6, 7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/notifications/unread-count`, () =>
      HttpResponse.json({ count: 0 }),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/meeting-rooms/schedule`, () =>
      HttpResponse.json(SCHEDULE),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/meeting-rooms`, () => HttpResponse.json([ROOM])),
    http.get(`${api}/companies/${COMPANY_ID}/room-bookings/mine`, () => HttpResponse.json([])),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({
        content: [
          { id: 'e-1', fullName: 'Nguyễn Văn A', code: 'PIG00001', status: 'ACTIVE' },
          { id: 'e-2', fullName: 'Lê Văn B', code: 'PIG00002', status: 'ACTIVE' },
        ],
        page: 0,
        size: 100,
        totalElements: 2,
        totalPages: 1,
      }),
    ),
  ];
}

async function openTomorrow(user: ReturnType<typeof userEvent.setup>): Promise<void> {
  await user.click(await screen.findByRole('button', { name: 'Ngày sau' }));
}

function renderPage(): void {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/meeting-rooms'] });
  render(
    <AppProviders queryClient={qc}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

function booking(startAt: string, endAt: string): RoomBooking {
  return {
    id: 'b-2',
    companyId: COMPANY_ID,
    roomId: 'room-1',
    roomName: 'Họp 1',
    title: 'Họp dự án',
    description: null,
    startAt,
    endAt,
    status: 'CONFIRMED',
    bookerAccountId: 'acc-1',
    bookerName: 'Người dùng',
    attendees: [],
    requestId: null,
    rejectionReason: null,
    editable: true,
    version: 0,
  };
}

describe('meeting rooms (TASK-070)', () => {
  it(
    'shows the grid, books a free slot, and applies a suggested slot after an overlap (TC-12)',
    async () => {
      const user = userEvent.setup();
      const bodies: { startAt: string; endAt: string }[] = [];
      server.use(
        ...baseHandlers(['CALENDAR:VIEW']),
        http.post(`${api}/companies/${COMPANY_ID}/room-bookings`, async ({ request }) => {
          const body = (await request.json()) as { startAt: string; endAt: string };
          bodies.push(body);
          if (bodies.length === 1) {
            return HttpResponse.json(
              {
                code: 'CAL_BOOKING_CONFLICT',
                status: 409,
                suggestions: [{ startAt: at('10:00'), endAt: at('11:00') }],
              },
              { status: 409 },
            );
          }
          return HttpResponse.json(booking(body.startAt, body.endAt), { status: 201 });
        }),
      );

      renderPage();
      await openTomorrow(user);

      expect(await screen.findByTestId('room-booking-cell')).toHaveTextContent('Giao ban');
      expect(screen.queryByRole('tab', { name: 'Danh mục phòng' })).not.toBeInTheDocument();

      await user.click(screen.getByRole('button', { name: 'Đặt Họp 1 lúc 10:30' }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tiêu đề'), 'Họp dự án');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(
        await within(dialog).findByText('Phòng đã có người đặt trong khung giờ này'),
      ).toBeVisible();
      await user.click(within(dialog).getByRole('button', { name: '10:00–11:00' }));
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(bodies).toHaveLength(2);
      });
      expect(bodies[0]).toMatchObject({ startAt: at('10:30'), endAt: at('11:30') });
      expect(bodies[1]).toMatchObject({ startAt: at('10:00'), endAt: at('11:00') });
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows the room catalogue tab to CALENDAR:CREATE holders',
    async () => {
      const user = userEvent.setup();
      server.use(...baseHandlers(['CALENDAR:VIEW', 'CALENDAR:CREATE']));

      renderPage();

      const tab = await screen.findByRole('tab', { name: 'Danh mục phòng' });
      await user.click(tab);
      expect(await screen.findByRole('button', { name: /Thêm phòng/ })).toBeVisible();
      expect(await screen.findByRole('cell', { name: 'Tầng 3' })).toBeVisible();
    },
    FLOW_TIMEOUT,
  );

  it(
    'lets CALENDAR:DELETE holders cancel another booking from the grid',
    async () => {
      const user = userEvent.setup();
      const cancelled: string[] = [];
      server.use(
        ...baseHandlers(['CALENDAR:VIEW', 'CALENDAR:DELETE']),
        http.post(`${api}/room-bookings/:id/cancel`, ({ params }) => {
          cancelled.push(String(params.id));
          return HttpResponse.json({ ...booking(at('09:00'), at('10:00')), status: 'CANCELLED' });
        }),
      );

      renderPage();
      await openTomorrow(user);

      await user.click(await screen.findByRole('button', { name: 'Huỷ lượt đặt: Giao ban' }));
      expect(await screen.findByText('Huỷ lượt đặt "Giao ban"?')).toBeInTheDocument();
      await user.click(await screen.findByRole('button', { name: 'Huỷ lượt đặt' }));

      await waitFor(() => {
        expect(cancelled).toEqual(['b-1']);
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'keeps booked cells read-only without CALENDAR:DELETE and locks slots that have passed',
    async () => {
      const user = userEvent.setup();
      server.use(...baseHandlers(['CALENDAR:VIEW']));

      renderPage();
      await openTomorrow(user);
      expect(await screen.findByTestId('room-booking-cell')).toBeVisible();
      expect(screen.queryByRole('button', { name: /Huỷ lượt đặt/ })).not.toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Đặt Họp 1 lúc 19:45' })).toBeEnabled();

      await user.click(screen.getByRole('button', { name: 'Ngày trước' }));
      await user.click(screen.getByRole('button', { name: 'Ngày trước' }));
      expect(await screen.findByRole('button', { name: 'Đặt Họp 1 lúc 19:45' })).toBeDisabled();
    },
    FLOW_TIMEOUT,
  );
});
