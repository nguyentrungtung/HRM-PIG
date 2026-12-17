import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type {
  CalendarEventDetail,
  CalendarEventRequest,
  CalendarOccurrence,
} from '../api/useCalendarApi';
import { vnTodayKey } from '../components/calendarUtils';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const server = setupServer();
const FLOW_TIMEOUT = 20_000;

beforeAll(() => {
  server.listen();
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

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
    http.get(`${api}/companies/${COMPANY_ID}/notifications`, () =>
      HttpResponse.json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/units`, () =>
      HttpResponse.json([
        {
          id: 'u-kho',
          companyId: COMPANY_ID,
          parentId: null,
          code: 'KHO',
          name: 'Phòng Kho',
          type: 'DEPARTMENT',
          headEmployeeId: null,
          headName: null,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({
        content: [
          {
            id: 'e-1',
            companyId: COMPANY_ID,
            unitId: 'u-kho',
            unitName: 'Phòng Kho',
            code: 'PIG00001',
            fullName: 'Nguyễn Văn A',
            email: 'a@hrm.vn',
            status: 'ACTIVE',
            jobTitle: 'Thủ kho',
          },
        ],
        page: 0,
        size: 100,
        totalElements: 1,
        totalPages: 1,
      }),
    ),
  ];
}

function renderCalendar(path = '/calendar?date=2026-03-15'): void {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={qc}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

const SAMPLE_OCCURRENCES: CalendarOccurrence[] = [
  {
    occurrenceKey: 'ev-1:1',
    eventId: 'ev-1',
    referenceId: 'ev-1',
    sourceType: 'COMPANY_EVENT',
    title: 'Giao ban',
    description: 'Giao ban đầu tuần',
    location: 'Phòng họp A',
    startAt: '2026-03-15T02:00:00Z',
    endAt: '2026-03-15T02:30:00Z',
    allDay: false,
    recurrenceRule: 'WEEKLY',
    remindMinutesBefore: 15,
    editable: true,
  },
  {
    occurrenceKey: 'leave:1',
    eventId: null,
    referenceId: 'req-1',
    sourceType: 'LEAVE',
    title: 'Nghỉ phép — Nguyễn Văn A',
    description: null,
    location: null,
    startAt: '2026-03-15T00:00:00Z',
    endAt: '2026-03-15T16:59:59Z',
    allDay: true,
    recurrenceRule: 'NONE',
    remindMinutesBefore: null,
    editable: false,
  },
];

const SAMPLE_DETAIL: CalendarEventDetail = {
  id: 'ev-1',
  companyId: COMPANY_ID,
  scope: 'COMPANY',
  ownerAccountId: 'acc-1',
  title: 'Giao ban',
  description: 'Giao ban đầu tuần',
  location: 'Phòng họp A',
  startAt: '2026-03-15T02:00:00Z',
  endAt: '2026-03-15T02:30:00Z',
  allDay: false,
  recurrenceRule: 'WEEKLY',
  recurrenceUntil: null,
  remindMinutesBefore: 15,
  audienceType: 'COMPANY',
  units: [],
  employees: [],
  editable: true,
  version: 0,
};

describe('calendar feature (TASK-069)', () => {
  it(
    'renders views, toggles layers, prevents double-submit on create, and confirms delete (TC-12)',
    async () => {
      const user = userEvent.setup();
      let postCalls = 0;
      let deleteCalls = 0;
      let occurrences = [...SAMPLE_OCCURRENCES];

      server.use(
        ...baseHandlers([
          'CALENDAR:VIEW',
          'CALENDAR:CREATE',
          'CALENDAR:UPDATE',
          'CALENDAR:DELETE',
          'EMPLOYEES:UPDATE',
          'DOCUMENTS:UPDATE',
        ]),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, ({ request }) => {
          const url = new URL(request.url);
          const layers = url.searchParams.getAll('layers');
          const filtered =
            layers.length === 0
              ? occurrences
              : occurrences.filter((o) => layers.includes(o.sourceType));
          return HttpResponse.json(filtered);
        }),
        http.get(`${api}/calendar/events/ev-1`, () => HttpResponse.json(SAMPLE_DETAIL)),
        http.post(`${api}/companies/${COMPANY_ID}/calendar/events`, async ({ request }) => {
          postCalls += 1;
          await new Promise((r) => setTimeout(r, 80));
          const body = (await request.json()) as { title: string; startAt: string; endAt: string };
          const created: CalendarEventDetail = {
            ...SAMPLE_DETAIL,
            id: 'ev-new',
            scope: 'PERSONAL',
            audienceType: 'SELF',
            title: body.title,
            startAt: body.startAt,
            endAt: body.endAt,
          };
          occurrences = [
            ...occurrences,
            {
              occurrenceKey: 'ev-new:1',
              eventId: 'ev-new',
              referenceId: 'ev-new',
              sourceType: 'PERSONAL_EVENT',
              title: body.title,
              description: null,
              location: null,
              startAt: body.startAt,
              endAt: body.endAt,
              allDay: false,
              recurrenceRule: 'NONE',
              remindMinutesBefore: 15,
              editable: true,
            },
          ];
          return HttpResponse.json(created, { status: 201 });
        }),
        http.delete(`${api}/calendar/events/ev-1`, () => {
          deleteCalls += 1;
          occurrences = occurrences.filter((o) => o.eventId !== 'ev-1');
          return new HttpResponse(null, { status: 204 });
        }),
      );

      renderCalendar();

      await waitFor(() => {
        expect(screen.getAllByText('Giao ban').length).toBeGreaterThan(0);
      });
      expect(screen.getByLabelText('Hạn hợp đồng')).toBeInTheDocument();
      expect(screen.getByLabelText('Hạn giấy tờ')).toBeInTheDocument();

      // Switch to Week and Day views
      await user.click(screen.getByText('Tuần'));
      await user.click(screen.getByText('Ngày'));
      expect(screen.getAllByText('Nghỉ phép — Nguyễn Văn A').length).toBeGreaterThan(0);

      // Toggle off LEAVE layer
      await user.click(screen.getByLabelText('Phép'));
      await waitFor(() => {
        expect(screen.queryByText('Nghỉ phép — Nguyễn Văn A')).not.toBeInTheDocument();
      });

      // Open create modal and double-click save -> only 1 POST sent
      await user.click(screen.getByRole('button', { name: /Sự kiện/i }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tiêu đề'), 'Nộp báo cáo');
      const saveBtn = within(dialog).getByRole('button', { name: 'Lưu sự kiện' });
      await user.dblClick(saveBtn);

      await waitFor(() => {
        expect(postCalls).toBe(1);
      });
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });

      // Open event detail drawer and delete via useConfirm
      const [firstBriefing] = screen.getAllByText('Giao ban');
      if (!firstBriefing) {
        throw new Error('Expected Giao ban occurrence');
      }
      await user.click(firstBriefing);
      const deleteBtn = await screen.findByRole('button', { name: 'Xoá sự kiện' });
      await user.click(deleteBtn);
      const [confirmTitle] = await screen.findAllByText('Xoá sự kiện "Giao ban"?');
      const confirmDialog = confirmTitle?.closest('[role="dialog"]');
      if (!(confirmDialog instanceof HTMLElement)) {
        throw new Error('Expected confirm dialog');
      }
      await user.click(within(confirmDialog).getByRole('button', { name: 'Xoá' }));

      await waitFor(() => {
        expect(deleteCalls).toBe(1);
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'hides company event option and HR expiry layers for regular employees, handles empty and error states',
    async () => {
      const user = userEvent.setup();
      let failFirst = true;

      server.use(
        ...baseHandlers(['CALENDAR:VIEW']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () => {
          if (failFirst) {
            failFirst = false;
            return HttpResponse.json(
              { status: 500, title: 'Error', code: 'INTERNAL_ERROR' },
              { status: 500 },
            );
          }
          return HttpResponse.json([]);
        }),
      );

      renderCalendar();

      // Error state shown on initial failure
      await waitFor(() => {
        expect(
          screen.getByText('Không tải được dữ liệu lịch, vui lòng thử lại'),
        ).toBeInTheDocument();
      });
      // HR-only layers are hidden for regular employee
      expect(screen.queryByLabelText('Hạn hợp đồng')).not.toBeInTheDocument();
      expect(screen.queryByLabelText('Hạn giấy tờ')).not.toBeInTheDocument();

      // Switch view to trigger reload -> Empty state
      await user.click(screen.getByText('Ngày'));
      await waitFor(() => {
        expect(screen.getByText('Không có sự kiện nào trong ngày')).toBeInTheDocument();
      });

      // Regular employee opens create modal -> no Company event scope option
      await user.click(screen.getByRole('button', { name: /Sự kiện/i }));
      const dialog = await screen.findByRole('dialog');
      expect(within(dialog).queryByText('Sự kiện công ty')).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});

function createDragTransfer() {
  return {
    effectAllowed: 'move',
    dropEffect: 'move',
    setData: vi.fn(),
    getData: vi.fn(),
  };
}

describe('calendar UX upgrade (TASK-086)', () => {
  it(
    'highlights today in Asia/Ho_Chi_Minh across empty month, week, and day views (TC-01)',
    async () => {
      const user = userEvent.setup();
      const todayKey = vnTodayKey();
      server.use(
        ...baseHandlers(['CALENDAR:VIEW']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () => HttpResponse.json([])),
      );

      renderCalendar('/calendar');

      await waitFor(() => {
        expect(
          screen.getByText('Chưa có sự kiện nào trong khoảng thời gian này'),
        ).toBeInTheDocument();
      });

      const todayCell = document.querySelector(`[data-date="${todayKey}"][data-today="true"]`);
      expect(todayCell).not.toBeNull();
      expect(todayCell).toHaveAttribute('aria-current', 'date');
      expect(todayCell?.className).toContain('bg-primary-bg');
      expect(within(todayCell as HTMLElement).getByText('Hôm nay')).toBeInTheDocument();

      // Week view still renders empty time grid with today highlighted
      await user.click(screen.getByText('Tuần'));
      await waitFor(() => {
        const weekToday = document.querySelector(`[data-date="${todayKey}"][data-today="true"]`);
        expect(weekToday).not.toBeNull();
        expect(weekToday).toHaveAttribute('aria-current', 'date');
      });

      // Day view renders empty time grid with today highlighted + empty hint
      await user.click(screen.getByText('Ngày'));
      await waitFor(() => {
        expect(screen.getByText('Không có sự kiện nào trong ngày')).toBeInTheDocument();
        const dayToday = document.querySelector(`[data-date="${todayKey}"][data-today="true"]`);
        expect(dayToday).not.toBeNull();
        expect(dayToday).toHaveAttribute('aria-current', 'date');
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'prefills EventFormModal when clicking day cells, hour slots, and all-day strip without shifting anchor (TC-02)',
    async () => {
      const user = userEvent.setup();
      server.use(
        ...baseHandlers(['CALENDAR:VIEW']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () =>
          HttpResponse.json(SAMPLE_OCCURRENCES),
        ),
      );

      renderCalendar('/calendar?date=2026-03-15');

      await waitFor(() => {
        expect(screen.getAllByText('Giao ban').length).toBeGreaterThan(0);
      });

      // Month view: click empty day cell 2026-03-18
      const mar18 = document.querySelector('[data-date="2026-03-18"]');
      if (!(mar18 instanceof HTMLElement)) {
        throw new Error('Expected 2026-03-18 day cell');
      }
      await user.click(mar18);
      let dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByLabelText('Bắt đầu')).toHaveValue('18/03/2026');
      expect(within(dialog).getByLabelText('Kết thúc')).toHaveValue('18/03/2026');
      // Heading stays on 03/2026 (anchor unchanged)
      expect(screen.getByText('03/2026')).toBeInTheDocument();
      await user.click(within(dialog).getByRole('button', { name: 'Huỷ' }));
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });

      // Switch to Day view -> click 14:00 slot
      await user.click(screen.getByText('Ngày'));
      const slot14 = await screen.findByRole('button', {
        name: 'Thêm lịch ngày 15/03/2026 lúc 14:00',
      });
      await user.click(slot14);
      dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByDisplayValue('14:00')).toBeInTheDocument();
      expect(within(dialog).getByDisplayValue('15:00')).toBeInTheDocument();
      await user.click(within(dialog).getByRole('button', { name: 'Huỷ' }));
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });

      // Click 23:00 slot -> end clamped to 23:59
      const slot23 = screen.getByRole('button', {
        name: 'Thêm lịch ngày 15/03/2026 lúc 23:00',
      });
      await user.click(slot23);
      dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByDisplayValue('23:00')).toBeInTheDocument();
      expect(within(dialog).getByDisplayValue('23:59')).toBeInTheDocument();
      await user.click(within(dialog).getByRole('button', { name: 'Huỷ' }));
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      });

      // Click all-day strip button -> allDay switch checked
      const allDayBtn = screen.getByRole('button', {
        name: 'Thêm lịch cả ngày 15/03/2026',
      });
      await user.click(allDayBtn);
      dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByRole('switch', { name: 'Cả ngày' })).toBeChecked();
    },
    FLOW_TIMEOUT,
  );

  it(
    'stops propagation on event pills and switches to day view on overflow count click (TC-03)',
    async () => {
      const user = userEvent.setup();
      const fiveEvents: CalendarOccurrence[] = Array.from({ length: 5 }, (_, idx) => ({
        occurrenceKey: `ev-${String(idx)}:1`,
        eventId: `ev-${String(idx)}`,
        referenceId: `ev-${String(idx)}`,
        sourceType: 'PERSONAL_EVENT',
        title: `Việc ${String(idx + 1)}`,
        description: null,
        location: null,
        startAt: `2026-03-15T0${String(idx + 1)}:00:00Z`,
        endAt: `2026-03-15T0${String(idx + 1)}:30:00Z`,
        allDay: false,
        recurrenceRule: 'NONE',
        remindMinutesBefore: null,
        editable: true,
      }));
      server.use(
        ...baseHandlers(['CALENDAR:VIEW']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () =>
          HttpResponse.json(fiveEvents),
        ),
        http.get(`${api}/calendar/events/ev-0`, () =>
          HttpResponse.json({
            ...SAMPLE_DETAIL,
            id: 'ev-0',
            scope: 'PERSONAL',
            audienceType: 'SELF',
            title: 'Việc 1',
            recurrenceRule: 'NONE',
          }),
        ),
      );

      renderCalendar('/calendar?date=2026-03-15');

      const firstPill = await screen.findByRole('button', { name: /Việc 1/ });
      await user.click(firstPill);
      // Only detail drawer opens — create modal must not open
      expect(await screen.findByText('Chỉ mình tôi')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Lưu sự kiện' })).not.toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Đóng' }));

      // Click "+1 sự kiện" switches to Day view of 15/03/2026 without opening create modal
      const moreBtn = screen.getByRole('button', { name: '+1 sự kiện' });
      await user.click(moreBtn);
      await waitFor(() => {
        expect(screen.getByText('15/03/2026')).toBeInTheDocument();
        expect(screen.getByText('Việc 5')).toBeInTheDocument();
      });
      expect(screen.queryByRole('button', { name: 'Lưu sự kiện' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'moves editable events via drag-and-drop with confirmation, warns on recurring series, and notifies on no-op drop (TC-05)',
    async () => {
      const user = userEvent.setup();
      const putPayloads: { id: string; body: CalendarEventRequest }[] = [];
      let getDetailCalls = 0;

      const recurringDetail: CalendarEventDetail = {
        ...SAMPLE_DETAIL,
        id: 'ev-1',
        recurrenceRule: 'WEEKLY',
        recurrenceUntil: '2026-03-29',
        version: 2,
      };

      server.use(
        ...baseHandlers(['CALENDAR:VIEW', 'CALENDAR:CREATE', 'CALENDAR:UPDATE', 'CALENDAR:DELETE']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () =>
          HttpResponse.json(SAMPLE_OCCURRENCES),
        ),
        http.get(`${api}/calendar/events/ev-1`, () => {
          getDetailCalls += 1;
          return HttpResponse.json(recurringDetail);
        }),
        http.put(`${api}/calendar/events/ev-1`, async ({ request }) => {
          const body = (await request.json()) as CalendarEventRequest;
          putPayloads.push({ id: 'ev-1', body });
          return HttpResponse.json({
            ...recurringDetail,
            startAt: body.startAt,
            endAt: body.endAt,
            recurrenceUntil: body.recurrenceUntil ?? null,
            version: 3,
          });
        }),
      );

      renderCalendar('/calendar?date=2026-03-15');

      const pill = await screen.findByRole('button', { name: /Giao ban/ });
      expect(pill).toHaveAttribute('draggable', 'true');

      const mar15 = document.querySelector('[data-date="2026-03-15"]');
      const mar18 = document.querySelector('[data-date="2026-03-18"]');
      if (!(mar15 instanceof HTMLElement) || !(mar18 instanceof HTMLElement)) {
        throw new Error('Expected day cells');
      }

      // Drop onto same date -> notify.info and 0 PUT calls
      fireEvent.dragStart(pill, { dataTransfer: createDragTransfer() });
      fireEvent.dragOver(mar15, { dataTransfer: createDragTransfer() });
      fireEvent.drop(mar15, { dataTransfer: createDragTransfer() });
      fireEvent.dragEnd(pill);

      expect(await screen.findByText('"Giao ban" đã ở đúng thời điểm này')).toBeInTheDocument();
      expect(putPayloads).toHaveLength(0);

      // Drop onto 2026-03-18 -> confirm dialog warns whole recurring series
      fireEvent.dragStart(pill, { dataTransfer: createDragTransfer() });
      fireEvent.dragOver(mar18, { dataTransfer: createDragTransfer() });
      expect(mar18).toHaveAttribute('data-drop', 'target');
      fireEvent.drop(mar18, { dataTransfer: createDragTransfer() });
      fireEvent.dragEnd(pill);

      const [confirmTitle] = await screen.findAllByText('Chuyển "Giao ban" sang 18/03/2026?');
      const confirmDialog = confirmTitle?.closest('[role="dialog"]');
      if (!(confirmDialog instanceof HTMLElement)) {
        throw new Error('Expected confirm dialog');
      }
      expect(confirmDialog).toHaveTextContent(/toàn bộ chuỗi lặp/);

      await user.click(within(confirmDialog).getByRole('button', { name: 'Chuyển lịch' }));

      await waitFor(() => {
        expect(putPayloads).toHaveLength(1);
      });
      expect(getDetailCalls).toBe(1);
      expect(putPayloads[0]?.body.startAt).toBe('2026-03-18T02:00:00.000Z');
      expect(putPayloads[0]?.body.endAt).toBe('2026-03-18T02:30:00.000Z');
      expect(putPayloads[0]?.body.recurrenceUntil).toBe('2026-04-01');
      expect(putPayloads[0]?.body.version).toBe(2);
      expect(await screen.findByText('Đã chuyển lịch sự kiện "Giao ban"')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows conflict alert and reloads feed when drag move returns 409 (TC-06)',
    async () => {
      const user = userEvent.setup();
      let feedFetches = 0;

      server.use(
        ...baseHandlers(['CALENDAR:VIEW', 'CALENDAR:UPDATE']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () => {
          feedFetches += 1;
          return HttpResponse.json(SAMPLE_OCCURRENCES);
        }),
        http.get(`${api}/calendar/events/ev-1`, () => HttpResponse.json(SAMPLE_DETAIL)),
        http.put(`${api}/calendar/events/ev-1`, () =>
          HttpResponse.json(
            { status: 409, title: 'Conflict', code: 'COMMON_CONFLICT' },
            { status: 409 },
          ),
        ),
      );

      renderCalendar('/calendar?date=2026-03-15');
      const pill = await screen.findByRole('button', { name: /Giao ban/ }, { timeout: 5000 });
      const beforeFetches = feedFetches;
      const mar17 = document.querySelector('[data-date="2026-03-17"]');
      if (!(mar17 instanceof HTMLElement)) {
        throw new Error('Expected 2026-03-17 cell');
      }

      fireEvent.dragStart(pill, { dataTransfer: createDragTransfer() });
      fireEvent.dragOver(mar17, { dataTransfer: createDragTransfer() });
      fireEvent.drop(mar17, { dataTransfer: createDragTransfer() });
      fireEvent.dragEnd(pill);

      const [confirmTitle] = await screen.findAllByText('Chuyển "Giao ban" sang 17/03/2026?');
      const confirmDialog = confirmTitle?.closest('[role="dialog"]');
      if (!(confirmDialog instanceof HTMLElement)) {
        throw new Error('Expected confirm dialog');
      }
      await user.click(within(confirmDialog).getByRole('button', { name: 'Chuyển lịch' }));

      expect(
        await screen.findByText('Sự kiện vừa được người khác thay đổi, vui lòng tải lại'),
      ).toBeInTheDocument();
      await waitFor(() => {
        expect(feedFetches).toBeGreaterThan(beforeFetches);
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'enforces CALENDAR:UPDATE for dragging and editing company events and keeps read-only layers non-draggable (TC-07)',
    async () => {
      const user = userEvent.setup();
      const mixedOccurrences: CalendarOccurrence[] = [
        ...SAMPLE_OCCURRENCES,
        {
          occurrenceKey: 'personal-1:1',
          eventId: 'personal-1',
          referenceId: 'personal-1',
          sourceType: 'PERSONAL_EVENT',
          title: 'Nhắc việc cá nhân',
          description: null,
          location: null,
          startAt: '2026-03-15T04:00:00Z',
          endAt: '2026-03-15T05:00:00Z',
          allDay: false,
          recurrenceRule: 'NONE',
          remindMinutesBefore: null,
          editable: true,
        },
        {
          occurrenceKey: 'meeting-1:1',
          eventId: 'meeting-1',
          referenceId: 'bk-1',
          sourceType: 'MEETING',
          title: 'Họp phòng lớn',
          description: null,
          location: 'Phòng lớn',
          startAt: '2026-03-15T07:00:00Z',
          endAt: '2026-03-15T08:00:00Z',
          allDay: false,
          recurrenceRule: 'NONE',
          remindMinutesBefore: 15,
          editable: false,
        },
      ];

      // User has CALENDAR:DELETE and CALENDAR:CREATE, but NOT CALENDAR:UPDATE
      server.use(
        ...baseHandlers(['CALENDAR:VIEW', 'CALENDAR:CREATE', 'CALENDAR:DELETE']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () =>
          HttpResponse.json(mixedOccurrences),
        ),
        http.get(`${api}/calendar/events/ev-1`, () => HttpResponse.json(SAMPLE_DETAIL)),
      );

      renderCalendar('/calendar?date=2026-03-15');

      const companyPill = await screen.findByRole('button', { name: /Giao ban/ });
      const personalPill = screen.getByRole('button', { name: /Nhắc việc cá nhân/ });
      const leavePill = screen.getByRole('button', { name: /Nghỉ phép — Nguyễn Văn A/ });
      const meetingPill = screen.getByRole('button', { name: /Họp phòng lớn/ });

      expect(personalPill).toHaveAttribute('draggable', 'true');
      expect(companyPill).toHaveAttribute('draggable', 'false');
      expect(leavePill).toHaveAttribute('draggable', 'false');
      expect(meetingPill).toHaveAttribute('draggable', 'false');

      // Opening COMPANY_EVENT detail hides Edit button (only Delete allowed without CALENDAR:UPDATE)
      await user.click(companyPill);
      expect(await screen.findByRole('button', { name: 'Xoá sự kiện' })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Sửa sự kiện' })).not.toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Đóng' }));

      // Targeted company event loads units through shared organization useUnits
      await user.click(screen.getByRole('button', { name: /Sự kiện/i }));
      const dialog = await screen.findByRole('dialog');
      await user.click(within(dialog).getByLabelText('Sự kiện công ty'));
      await user.click(within(dialog).getByLabelText('Chọn đơn vị / nhân viên'));
      await user.click(within(dialog).getByLabelText('Mời đơn vị'));
      expect(await screen.findByText('Phòng Kho')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'preserves unsaved edits after failed PUT and isolates drag errors while refreshing on 404 (TC-09)',
    async () => {
      const user = userEvent.setup();
      let feedFetches = 0;
      let detailCalls = 0;

      server.use(
        ...baseHandlers(['CALENDAR:VIEW', 'CALENDAR:CREATE', 'CALENDAR:UPDATE']),
        http.get(`${api}/companies/${COMPANY_ID}/calendar/events`, () => {
          feedFetches += 1;
          return HttpResponse.json(SAMPLE_OCCURRENCES);
        }),
        http.get(`${api}/calendar/events/ev-1`, () => {
          detailCalls += 1;
          if (detailCalls === 1) {
            return HttpResponse.json(SAMPLE_DETAIL);
          }
          return HttpResponse.json(
            { status: 404, title: 'Not found', code: 'COMMON_NOT_FOUND' },
            { status: 404 },
          );
        }),
        http.put(`${api}/calendar/events/ev-1`, () =>
          HttpResponse.json(
            { status: 422, title: 'Invalid audience', code: 'CAL_INVALID_AUDIENCE' },
            { status: 422 },
          ),
        ),
      );

      renderCalendar('/calendar?date=2026-03-15');

      // 1. Open Edit modal, change title, submit -> 422 must keep unsaved title intact
      const pill = await screen.findByRole('button', { name: /Giao ban/ }, { timeout: 5000 });
      await user.click(pill);
      await user.click(await screen.findByRole('button', { name: 'Sửa sự kiện' }));
      const saveBtn = await screen.findByRole('button', { name: 'Lưu sự kiện' });
      const editDialog = saveBtn.closest('[role="dialog"]');
      if (!(editDialog instanceof HTMLElement)) {
        throw new Error('Expected edit modal dialog');
      }
      const titleInput = within(editDialog).getByLabelText('Tiêu đề');
      await user.clear(titleInput);
      await user.type(titleInput, 'Tiêu đề chưa lưu');
      await user.click(saveBtn);

      expect(
        await within(editDialog).findByText(
          'Vui lòng chọn đơn vị hoặc nhân viên hợp lệ thuộc công ty',
        ),
      ).toBeInTheDocument();
      expect(within(editDialog).getByLabelText('Tiêu đề')).toHaveValue('Tiêu đề chưa lưu');

      await user.click(within(editDialog).getByRole('button', { name: 'Huỷ' }));
      await waitFor(() => {
        expect(screen.queryByRole('button', { name: 'Lưu sự kiện' })).not.toBeInTheDocument();
      });
      await user.click(screen.getByRole('button', { name: 'Đóng' }));

      // 2. Drag event -> GET detail returns 404 -> closable error alert + feed refetch + no leak into create modal
      const beforeFetches = feedFetches;
      const mar18 = document.querySelector('[data-date="2026-03-18"]');
      if (!(mar18 instanceof HTMLElement)) {
        throw new Error('Expected 2026-03-18 cell');
      }
      fireEvent.dragStart(pill, { dataTransfer: createDragTransfer() });
      fireEvent.dragOver(mar18, { dataTransfer: createDragTransfer() });
      fireEvent.drop(mar18, { dataTransfer: createDragTransfer() });
      fireEvent.dragEnd(pill);

      const [confirmTitle] = await screen.findAllByText('Chuyển "Giao ban" sang 18/03/2026?');
      const confirmDialog = confirmTitle?.closest('[role="dialog"]');
      if (!(confirmDialog instanceof HTMLElement)) {
        throw new Error('Expected confirm dialog');
      }
      await user.click(within(confirmDialog).getByRole('button', { name: 'Chuyển lịch' }));

      expect(await screen.findByText('Không tìm thấy sự kiện')).toBeInTheDocument();
      await waitFor(() => {
        expect(feedFetches).toBeGreaterThan(beforeFetches);
      });

      // Opening create modal clears moveError and does not show any stale error inside the modal
      await user.click(screen.getByRole('button', { name: /Sự kiện/i }));
      const createSaveBtn = await screen.findByRole('button', { name: 'Lưu sự kiện' });
      const createDialog = createSaveBtn.closest('[role="dialog"]');
      if (!(createDialog instanceof HTMLElement)) {
        throw new Error('Expected create modal dialog');
      }
      expect(within(createDialog).queryByRole('alert')).not.toBeInTheDocument();
      expect(screen.queryByText('Không tìm thấy sự kiện')).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
