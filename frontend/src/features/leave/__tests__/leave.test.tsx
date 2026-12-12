import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { LeaveAdjustment, LeaveBalance, LeavePolicy } from '../api/useLeave';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const EMP_ID = '0190f0d6-0000-7000-8000-0000000000e1';
const FLOW_TIMEOUT = 20_000;
const FIRST_LOAD = { timeout: 10_000 };

function leaveBackend(permissions: string[]) {
  let policy: LeavePolicy = {
    companyId: COMPANY_ID,
    baseDays: 12,
    seniorityBonusDays: 1,
    seniorityStepYears: 5,
    accrueMonthly: true,
    carryOverExpiryMonth: 3,
    carryOverExpiryDay: 31,
    version: 0,
  };
  let balance: LeaveBalance = {
    employeeId: EMP_ID,
    employeeCode: 'PIG00001',
    employeeName: 'Nguyễn Nhân Viên',
    unitId: '0190f0d6-0000-7000-8000-0000000000u1',
    hireDate: '2021-01-10',
    year: new Date().getFullYear(),
    annualQuota: 13,
    entitled: 6.5,
    carriedOver: 2,
    adjusted: 0,
    used: 1,
    remaining: 7.5,
  };
  const adjustments: LeaveAdjustment[] = [];
  let adjustCount = 0;
  let policySaveCount = 0;

  const handlers: HttpHandler[] = [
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
    http.get(`${api}/companies/${COMPANY_ID}/leave-policy`, () => HttpResponse.json(policy)),
    http.put(`${api}/companies/${COMPANY_ID}/leave-policy`, async ({ request }) => {
      policySaveCount += 1;
      const body = (await request.json()) as Omit<LeavePolicy, 'companyId'>;
      policy = { ...policy, ...body, version: policy.version + 1 };
      return HttpResponse.json(policy);
    }),
    http.get(`${api}/companies/${COMPANY_ID}/leave-balances`, () =>
      HttpResponse.json({
        content: [balance],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/leave-balances/${EMP_ID}/adjustments`, () =>
      HttpResponse.json(adjustments),
    ),
    http.post(
      `${api}/companies/${COMPANY_ID}/leave-balances/${EMP_ID}/adjustments`,
      async ({ request }) => {
        adjustCount += 1;
        await delay(80);
        const body = (await request.json()) as { year: number; deltaDays: number; reason: string };
        adjustments.unshift({
          id: `adj-${String(adjustments.length + 1)}`,
          employeeId: EMP_ID,
          year: body.year,
          deltaDays: body.deltaDays,
          reason: body.reason,
          createdBy: null,
          createdAt: '2026-12-12T03:00:00Z',
        });
        balance = {
          ...balance,
          adjusted: balance.adjusted + body.deltaDays,
          remaining: balance.remaining + body.deltaDays,
        };
        return HttpResponse.json(balance, { status: 201 });
      },
    ),
  ];

  return {
    handlers,
    get adjustCount() {
      return adjustCount;
    },
    get policySaveCount() {
      return policySaveCount;
    },
  };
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

describe('leave balances and policy page', () => {
  it(
    'displaysBalancesValidatesAdjustmentReasonAndUpdatesPolicy',
    async () => {
      const backend = leaveBackend(['ATTENDANCE:VIEW', 'ATTENDANCE:UPDATE']);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/leave-balances');

      expect(await screen.findByText('Nguyễn Nhân Viên', {}, FIRST_LOAD)).toBeInTheDocument();
      expect(screen.getByText('Chính sách phép năm')).toBeInTheDocument();

      // Save policy
      await user.click(screen.getByRole('button', { name: 'Lưu chính sách' }));
      await waitFor(() => {
        expect(backend.policySaveCount).toBe(1);
      });
      expect(await screen.findByText('Đã lưu chính sách phép')).toBeInTheDocument();

      // Open adjust modal -> submit without reason is blocked (AC6)
      await user.click(screen.getByRole('button', { name: 'Điều chỉnh' }));
      const modal = await screen.findByRole('dialog');
      await user.type(within(modal).getByLabelText('Số ngày (+/−, bước 0,5)'), '1.5');
      await user.click(within(modal).getByRole('button', { name: 'Lưu điều chỉnh' }));
      expect(await within(modal).findByText('Vui lòng nhập lý do điều chỉnh')).toBeInTheDocument();
      expect(backend.adjustCount).toBe(0);

      // Enter reason and double-click save -> only 1 POST sent
      await user.type(within(modal).getByLabelText('Lý do'), 'Bù ngày trực lễ');
      await user.dblClick(within(modal).getByRole('button', { name: 'Lưu điều chỉnh' }));

      await waitFor(() => {
        expect(backend.adjustCount).toBe(1);
      });
      expect(await screen.findByText('Đã điều chỉnh quỹ phép')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'hidesPolicyAndAdjustmentControlsForViewerOnly',
    async () => {
      const backend = leaveBackend(['ATTENDANCE:VIEW']);
      server.use(...backend.handlers);
      renderAt('/leave-balances');

      expect(await screen.findByText('Nguyễn Nhân Viên', {}, FIRST_LOAD)).toBeInTheDocument();
      expect(screen.queryByText('Chính sách phép năm')).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Điều chỉnh' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
