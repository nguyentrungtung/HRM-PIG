import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { pickRange } from '../../../shared/ui/__tests__/pickers.spec';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Holiday, Shift, ShiftAssignment, WorkSchedule } from '../api/useAttendance';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';
const FLOW_TIMEOUT = 20_000;
const FIRST_LOAD = { timeout: 10_000 };

function attendanceBackend(permissions: string[]) {
  const shifts: Shift[] = [
    {
      id: 's-1',
      companyId: COMPANY_ID,
      name: 'Hành chính',
      startTime: '08:00:00',
      endTime: '17:00:00',
      breakMinutes: 60,
      lateGraceMinutes: 15,
      earlyLeaveGraceMinutes: 15,
      overnight: false,
      sessions: [],
      version: 0,
    },
  ];
  let schedule: WorkSchedule = {
    companyId: COMPANY_ID,
    weeklyDaysOff: [6, 7],
    year: 2027,
    month: 4,
    standardWorkdays: 22,
  };
  const holidays: Holiday[] = [];
  const assignments: ShiftAssignment[] = [];
  let createShiftCount = 0;
  let overlapOnAssign = true;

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
    http.get(`${api}/companies/${COMPANY_ID}/units`, () =>
      HttpResponse.json([
        {
          id: UNIT_ID,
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
    http.get(`${api}/companies/${COMPANY_ID}/shifts`, () => HttpResponse.json(shifts)),
    http.post(`${api}/companies/${COMPANY_ID}/shifts`, async ({ request }) => {
      createShiftCount += 1;
      await delay(80);
      const body = (await request.json()) as {
        name: string;
        startTime: string;
        endTime: string;
        breakMinutes: number;
        lateGraceMinutes: number;
        earlyLeaveGraceMinutes: number;
      };
      const created: Shift = {
        id: `s-${String(shifts.length + 1)}`,
        companyId: COMPANY_ID,
        name: body.name,
        startTime: body.startTime,
        endTime: body.endTime,
        breakMinutes: body.breakMinutes,
        lateGraceMinutes: body.lateGraceMinutes,
        earlyLeaveGraceMinutes: body.earlyLeaveGraceMinutes,
        overnight: body.endTime < body.startTime,
        sessions: [],
        version: 0,
      };
      shifts.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.get(`${api}/companies/${COMPANY_ID}/work-schedule`, () => HttpResponse.json(schedule)),
    http.put(`${api}/companies/${COMPANY_ID}/work-schedule`, async ({ request }) => {
      const body = (await request.json()) as { weeklyDaysOff: number[] };
      schedule = { ...schedule, weeklyDaysOff: body.weeklyDaysOff, standardWorkdays: 26 };
      return HttpResponse.json(schedule);
    }),
    http.get(`${api}/companies/${COMPANY_ID}/holidays`, () => HttpResponse.json(holidays)),
    http.get(`${api}/companies/${COMPANY_ID}/shift-assignments`, () =>
      HttpResponse.json({
        content: assignments,
        page: 0,
        size: 20,
        totalElements: assignments.length,
        totalPages: 1,
      }),
    ),
    http.post(`${api}/companies/${COMPANY_ID}/shift-assignments`, () => {
      if (overlapOnAssign) {
        return HttpResponse.json(
          { code: 'ATT_SHIFT_ASSIGNMENT_OVERLAP', title: 'Overlap' },
          { status: 422 },
        );
      }
      return HttpResponse.json({}, { status: 201 });
    }),
  ];

  return {
    handlers,
    get createShiftCount() {
      return createShiftCount;
    },
    setOverlap: (v: boolean) => {
      overlapOnAssign = v;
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

describe('attendance schedule pages', () => {
  it(
    'managesShiftsScheduleAndAssignments',
    async () => {
      const backend = attendanceBackend([
        'ATTENDANCE:VIEW',
        'ATTENDANCE:UPDATE',
        'ATTENDANCE:DELETE',
      ]);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/shifts');

      // Initial shift table renders
      expect(await screen.findByText('Hành chính', {}, FIRST_LOAD)).toBeInTheDocument();

      // Add a night shift and double-click save -> only 1 POST request sent
      await user.click(screen.getByRole('button', { name: /Thêm ca/ }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên ca'), 'Ca Đêm');
      const saveBtn = within(dialog).getByRole('button', { name: 'Lưu ca' });
      await user.dblClick(saveBtn);

      await waitFor(() => {
        expect(backend.createShiftCount).toBe(1);
      });
      expect(await screen.findByText('Đã lưu ca làm')).toBeInTheDocument();

      // Switch to Schedule tab and save weekly days off
      await user.click(screen.getByRole('tab', { name: 'Lịch nghỉ & ngày lễ' }));
      expect(await screen.findByText(/Công chuẩn tháng 4\/2027: 22 ngày/)).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Lưu ngày nghỉ tuần' }));
      expect(await screen.findByText('Đã lưu ngày nghỉ tuần')).toBeInTheDocument();

      // Switch to Assignments tab and verify 422 overlap error displays cleanly
      await user.click(screen.getByRole('tab', { name: 'Gán ca' }));
      await user.click(await screen.findByRole('button', { name: /Gán ca/ }));
      const assignModal = await screen.findByRole('dialog');

      const shiftSelect = within(assignModal).getAllByRole('combobox')[0];
      expect(shiftSelect).toBeDefined();
      if (shiftSelect) {
        await user.click(shiftSelect);
      }
      await user.click(
        await screen.findByText('Hành chính', { selector: '.ant-select-item-option-content' }),
      );

      const unitSelect = within(assignModal).getAllByRole('combobox')[2];
      expect(unitSelect).toBeDefined();
      if (unitSelect) {
        await user.click(unitSelect);
      }
      await user.click(
        await screen.findByText('Phòng Kho', { selector: '.ant-select-item-option-content' }),
      );

      await pickRange(user, 'Thời gian áp dụng', '01/03/2027', '31/12/2027');
      await user.click(within(assignModal).getByRole('button', { name: 'Lưu gán ca' }));

      expect(
        await within(assignModal).findByText(
          'Đối tượng đã có ca trong khoảng ngày này (chồng ngày)',
        ),
      ).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
