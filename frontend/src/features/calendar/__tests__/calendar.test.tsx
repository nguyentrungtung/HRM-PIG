import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { CalendarEventDetail, CalendarOccurrence } from '../api/useCalendarApi';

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
