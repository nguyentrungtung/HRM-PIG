import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import dayjs from 'dayjs';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Timesheet, TimesheetDay } from '../api/useTimesheet';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const EMPLOYEE_ID = '0190f0d6-0000-7000-8000-0000000000e1';
const MONTH = dayjs().subtract(1, 'month').format('YYYY-MM');
const FLOW_TIMEOUT = 20_000;
const FIRST_LOAD = { timeout: 10_000 };

const LEGEND = [
  { code: 'WORK', symbol: 'X', defaultSymbol: 'X' },
  { code: 'ABSENT', symbol: 'V', defaultSymbol: 'V' },
  { code: 'MISSING_OUT', symbol: 'KR', defaultSymbol: 'KR' },
  { code: 'WEEKLY_OFF', symbol: 'NT', defaultSymbol: 'NT' },
  { code: 'ANNUAL', symbol: 'P', defaultSymbol: 'P' },
];

function day(date: string, symbol: string, extra: Partial<TimesheetDay> = {}): TimesheetDay {
  return {
    date,
    symbol,
    standardUnits: 1,
    workUnits: symbol === 'X' ? 1 : 0,
    lateMinutes: 0,
    earlyMinutes: 0,
    lateStayMinutes: 0,
    overtimeHours: 0,
    missingData: false,
    flags: [],
    manual: null,
    applyLeave: false,
    leaveApplied: 0,
    ...extra,
  };
}

function sheet(status: Timesheet['status']): Timesheet {
  return {
    companyId: COMPANY_ID,
    month: MONTH,
    status,
    computedAt: '2026-12-01T03:00:00Z',
    computedByName: 'Lê HR',
    closedAt: status === 'CLOSED' ? '2026-12-02T03:00:00Z' : null,
    closedByName: status === 'CLOSED' ? 'Lê HR' : null,
    versions: status === 'CLOSED' ? 1 : 0,
    lateBuckets: [10],
    legend: LEGEND,
    rows: [
      {
        employeeId: EMPLOYEE_ID,
        employeeCode: 'PIG001',
        fullName: 'Nguyễn Văn An',
        unitId: null,
        unitName: 'Phòng Kho',
        days: [
          day(`${MONTH}-01`, 'X'),
          day(`${MONTH}-02`, 'V'),
          day(`${MONTH}-03`, 'KR', { missingData: true }),
        ],
        totals: {
          standardUnits: 3,
          workUnits: 1,
          paidUnits: 1,
          absentUnits: 1,
          absenceUnits: {},
          missingDays: 1,
          lateCounts: [0, 0],
          lateMinutes: 0,
          earlyCount: 0,
          earlyMinutes: 0,
          lateStayMinutes: 0,
          overtimeHours: 0,
          overtimeWeightedHours: 0,
          holidayUnits: 0,
          unpaidUnits: 0,
          insuranceUnits: 0,
          noSocialInsurance: false,
        },
      },
    ],
  };
}

function baseHandlers(permissions: string[]): HttpHandler[] {
  return [
    http.get(`${api}/auth/csrf`, () => HttpResponse.json({ token: 'csrf' })),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Pig',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [6, 7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: '0190f0d6-0000-7000-8000-0000000000a1',
        email: 'hr@example.com',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions }],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
  ];
}

/** HR's backend: the month starts uncomputed; closing is refused once for a waiting request. */
function hrBackend() {
  let current: Timesheet | null = null;
  const closeBodies: unknown[] = [];
  const handlers: HttpHandler[] = [
    ...baseHandlers(['TIMESHEETS:VIEW', 'TIMESHEETS:UPDATE']),
    http.get(`${api}/companies/${COMPANY_ID}/timesheets/:month`, () =>
      current
        ? HttpResponse.json(current)
        : HttpResponse.json({ code: 'ATT_TIMESHEET_NOT_FOUND' }, { status: 404 }),
    ),
    http.post(`${api}/companies/${COMPANY_ID}/timesheets/:month/recompute`, () => {
      current = sheet('DRAFT');
      return HttpResponse.json(current);
    }),
    http.put(
      `${api}/companies/${COMPANY_ID}/timesheets/:month/days/:employeeId/:date/apply-leave`,
      () =>
        HttpResponse.json(
          { code: 'ATT_LEAVE_NOT_ENOUGH', remaining: 0.5, wanted: 1 },
          { status: 422 },
        ),
    ),
    http.post(`${api}/companies/${COMPANY_ID}/timesheets/:month/close`, async ({ request }) => {
      const body = (await request.json()) as { force?: boolean };
      closeBodies.push(body);
      if (!body.force) {
        return HttpResponse.json(
          {
            code: 'ATT_TIMESHEET_PENDING_REQUESTS',
            pendingRequests: [
              {
                requestId: 'r-1',
                employeeId: EMPLOYEE_ID,
                submitterName: 'Nguyễn Văn An',
                typeName: 'Nghỉ phép năm',
                fromDate: `${MONTH}-02`,
                toDate: `${MONTH}-02`,
              },
            ],
          },
          { status: 409 },
        );
      }
      current = sheet('CLOSED');
      return HttpResponse.json(current);
    }),
  ];
  return { handlers, closeBodies };
}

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

function renderAt(path: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('timesheet pages', () => {
  it(
    'hrComputesTicksLeaveAndClosesWithAReason',
    async () => {
      const backend = hrBackend();
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/timesheets');

      // not computed yet: HR may compute the draft
      expect(await screen.findByText(/chưa được tính/, {}, FIRST_LOAD)).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: /Tính lại/ }));
      expect(await screen.findByText('Nguyễn Văn An')).toBeInTheDocument();
      expect(screen.getAllByText('Tạm tính').length).toBeGreaterThan(0);

      // AC19/AC22: legend under the grid, export link to the .xlsx
      expect(screen.getByRole('region', { name: 'Chú thích ký hiệu' })).toBeInTheDocument();
      expect(screen.getByRole('link', { name: /Xuất Excel/ })).toHaveAttribute(
        'href',
        `/api/v1/companies/${COMPANY_ID}/timesheets/${MONTH}/export`,
      );

      // AC18: ticking leave with a short balance shows the numbers
      await user.click(screen.getByRole('button', { name: `${MONTH}-02: V` }));
      const dayDialog = await screen.findByRole('dialog');
      await user.click(within(dayDialog).getByRole('switch'));
      expect(
        await within(dayDialog).findByText('Quỹ phép không đủ: còn 0.5 ngày, cần 1 ngày.'),
      ).toBeInTheDocument();
      await user.click(within(dayDialog).getByRole('button', { name: 'Huỷ' }));

      // AC34: a waiting request blocks the close until HR closes anyway with a reason
      await user.click(screen.getByRole('button', { name: /Chốt bảng công/ }));
      const closeTitle = await screen.findByText(/Chốt bảng công tháng/);
      const closeDialog = closeTitle.closest<HTMLElement>('[role="dialog"]') ?? document.body;
      await user.click(within(closeDialog).getByRole('button', { name: 'Chốt' }));
      expect(await within(closeDialog).findByText(/Nghỉ phép năm/)).toBeInTheDocument();
      await user.click(within(closeDialog).getByRole('checkbox'));
      expect(within(closeDialog).getByRole('button', { name: 'Chốt' })).toBeDisabled();
      await user.type(within(closeDialog).getByRole('textbox'), 'Đơn sẽ duyệt sau');
      await user.click(within(closeDialog).getByRole('button', { name: 'Chốt' }));

      expect(await screen.findByRole('button', { name: /Mở khoá/ })).toBeInTheDocument();
      expect(backend.closeBodies.at(-1)).toEqual({ force: true, reason: 'Đơn sẽ duyệt sau' });
      await waitFor(() => {
        expect(screen.getAllByText('Đã chốt').length).toBeGreaterThan(0);
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'employeeSeesOwnDraftLabelledTamTinh',
    async () => {
      server.use(
        ...baseHandlers([]),
        http.get(`${api}/attendance/my-timesheets/:month`, () => HttpResponse.json(sheet('DRAFT'))),
      );
      renderAt('/my-timesheets');

      expect(
        await screen.findByRole('heading', { name: 'Bảng công của tôi' }, FIRST_LOAD),
      ).toBeInTheDocument();
      expect(await screen.findByText('Tạm tính')).toBeInTheDocument();
      expect(screen.getByText(/bản tạm tính/)).toBeInTheDocument();
      expect(screen.getByLabelText(`${MONTH}-03: KR`)).toBeInTheDocument();
      expect(screen.getByText('Thiếu giờ ra')).toBeInTheDocument();
      // read-only: cells are not buttons
      expect(screen.queryByRole('button', { name: `${MONTH}-01: X` })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
