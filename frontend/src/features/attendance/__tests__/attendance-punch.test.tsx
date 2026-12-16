import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type {
  AttendanceImportResult,
  ImportBatchSummary,
  ImportMapping,
  MyAttendanceCalendar,
} from '../api/useAttendance';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

interface ImportCalls {
  urls: string[];
  links: unknown[];
}

function punchBackend(options: { outsideArea?: boolean; calls?: ImportCalls } = {}) {
  let calendar: MyAttendanceCalendar = {
    month: '2026-12',
    employeeId: 'e-1',
    employeeName: 'Nguyễn Văn A',
    standardWorkdays: 23,
    totalWorkdays: 1,
    totalLateMinutes: 0,
    totalEarlyLeaveMinutes: 0,
    days: [
      {
        date: '2026-12-12',
        shiftName: 'Hành chính',
        shiftStart: '08:00:00',
        shiftEnd: '17:00:00',
        weekend: false,
        holiday: false,
        workday: 1,
        lateMinutes: 0,
        earlyLeaveMinutes: 0,
        punches: [],
      },
    ],
  };

  const mappings: ImportMapping[] = [
    {
      id: 'm-1',
      companyId: COMPANY_ID,
      name: 'Máy ZKTeco',
      attendanceCodeColumn: 'Mã CC',
      timeMode: 'SINGLE',
      datetimeColumn: 'Thời gian',
      datetimeFormat: 'yyyy-MM-dd HH:mm:ss',
      dateColumn: null,
      timeColumn: null,
      dateFormat: null,
      timeFormat: null,
      headerRow: 1,
      version: 0,
    },
  ];
  const batches: ImportBatchSummary[] = [];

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
        id: 'u-1',
        email: 'user@hrm.local',
        fullName: 'Nguyễn Văn A',
        activeCompanyId: COMPANY_ID,
        systemAdmin: false,
        companies: [
          {
            companyId: COMPANY_ID,
            companyCode: 'PIG',
            companyName: 'Pig',
            permissions: ['ATTENDANCE:VIEW', 'ATTENDANCE:UPDATE', 'ATTENDANCE:DELETE'],
          },
        ],
      }),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/units`, () =>
      HttpResponse.json([{ id: UNIT_ID, parentId: null, name: 'Văn phòng', type: 'BRANCH' }]),
    ),
    http.get(`${api}/attendance/my-calendar`, () => HttpResponse.json(calendar)),
    http.post(`${api}/attendance/punches`, () => {
      if (options.outsideArea) {
        return HttpResponse.json(
          { status: 422, code: 'ATT_OUTSIDE_ALLOWED_AREA', detail: 'Outside allowed area' },
          { status: 422 },
        );
      }
      const punch = {
        id: 'p-1',
        employeeId: 'e-1',
        punchedAt: '2026-12-12T07:58:00+07:00',
        workDate: '2026-12-12',
        source: 'WEB' as const,
        clientIp: '127.0.0.1',
        latitude: null,
        longitude: null,
      };
      calendar = {
        ...calendar,
        days: calendar.days.map((d, idx) => (idx === 0 ? { ...d, punches: [punch] } : d)),
      };
      return HttpResponse.json(punch, { status: 201 });
    }),
    http.get(`${api}/companies/${COMPANY_ID}/attendance-import-mappings`, () =>
      HttpResponse.json(mappings),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/attendance-imports`, () => HttpResponse.json(batches)),
    http.get(`${api}/companies/${COMPANY_ID}/attendance-locations`, () => HttpResponse.json([])),
    http.post(`${api}/companies/${COMPANY_ID}/attendance-code-links`, async ({ request }) => {
      options.calls?.links.push(await request.json());
      return new HttpResponse(null, { status: 204 });
    }),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({
        content: [{ id: 'e-9', code: 'PIG0009', fullName: 'Trần Thị B' }],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
    ),
    http.post(`${api}/companies/${COMPANY_ID}/attendance-imports`, ({ request }) => {
      options.calls?.urls.push(request.url);
      const wiseEye = new URL(request.url).searchParams.get('format') === 'WISE_EYE_ON39';
      const result: AttendanceImportResult = {
        format: wiseEye ? 'WISE_EYE_ON39' : 'COLUMNS',
        periodFrom: wiseEye ? '2026-11-01' : null,
        periodTo: wiseEye ? '2026-11-30' : null,
        unmatchedCodes: wiseEye
          ? [{ attendanceCode: '00042', employeeName: 'Nhân viên B', punches: 2 }]
          : [],
        batchId: 'b-1',
        fileName: 'punches.xlsx',
        totalRows: 15,
        insertedCount: 5,
        skippedDuplicates: 0,
        errorCount: 10,
        errors: [
          {
            rowNumber: 7,
            attendanceCode: 'UNKNOWN-0',
            rawTimestamp: '01/12/2026 08:00',
            reason: 'Attendance code does not match any active employee',
          },
        ],
      };
      return HttpResponse.json(result);
    }),
  ];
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

function openPage(path: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return { user: userEvent.setup() };
}

describe('Web punch & timekeeper import pages', () => {
  it(
    'records a web punch and displays the punched time and calendar (AC1, AC3)',
    async () => {
      server.use(...punchBackend());
      const { user } = openPage('/my-attendance');

      const punchBtn = await screen.findByRole('button', { name: /CHẤM CÔNG/i }, FIRST_LOAD);
      expect(await screen.findByText('Hành chính (08:00:00–17:00:00)')).toBeInTheDocument();

      await user.click(punchBtn);
      expect((await screen.findAllByText(/Đã chấm công 07:58/i)).length).toBeGreaterThanOrEqual(1);
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows explanation request button when outside allowed IP/GPS area (AC2)',
    async () => {
      server.use(...punchBackend({ outsideArea: true }));
      const { user } = openPage('/my-attendance');

      const punchBtn = await screen.findByRole('button', { name: /CHẤM CÔNG/i }, FIRST_LOAD);
      await user.click(punchBtn);

      expect(
        await screen.findByRole('button', { name: /Gửi đơn giải trình/i }),
      ).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'uploads a timekeeper file and displays summary and error rows (AC4, AC5)',
    async () => {
      server.use(...punchBackend());
      const { user } = openPage('/attendance-imports');

      const fileInput = await screen.findByLabelText(/Chọn file/i, {}, FIRST_LOAD);
      const file = new File(['x'], 'punches.xlsx');
      await user.upload(fileInput, file);

      const uploadBtn = screen.getByRole('button', { name: /Tải lên & nhập công/i });
      await user.click(uploadBtn);

      expect(
        await screen.findByText(/Tổng: 15 · Đã ghi: 5 · Bỏ qua trùng: 0 · Lỗi: 10/i),
      ).toBeInTheDocument();
      expect(await screen.findByText('UNKNOWN-0')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'imports a Wise Eye On 39 statement and links an unknown code to an employee (AC7, AC10, AC28)',
    async () => {
      const calls: ImportCalls = { urls: [], links: [] };
      server.use(...punchBackend({ calls }));
      const { user } = openPage('/attendance-imports');

      expect(
        await screen.findByText(/Wise Eye On 39 \(bảng tổng hợp/i, {}, FIRST_LOAD),
      ).toBeInTheDocument();
      const fileInput = screen.getByLabelText(/Chọn file/i);
      await user.upload(fileInput, new File(['x'], 'T11.26.xlsx'));
      await user.click(screen.getByRole('button', { name: /Tải lên & nhập công/i }));

      expect(
        await screen.findByText('Kỳ chấm công trong file: 01/11/2026 – 30/11/2026'),
      ).toBeInTheDocument();
      const url = new URL(calls.urls[0] ?? '');
      expect(url.searchParams.get('format')).toBe('WISE_EYE_ON39');
      expect(url.searchParams.has('mappingId')).toBe(false);

      const row = (await screen.findByText('Nhân viên B')).closest('tr');
      expect(row).not.toBeNull();
      if (row) {
        await user.click(within(row).getByRole('combobox'));
        await user.click(
          await screen.findByText('Trần Thị B (PIG0009)', {
            selector: '.ant-select-item-option-content',
          }),
        );
        await user.click(within(row).getByRole('button', { name: 'Gắn mã 00042' }));
      }
      expect(await screen.findByText('Đã gắn')).toBeInTheDocument();
      expect(calls.links).toEqual([{ attendanceCode: '00042', employeeId: 'e-9' }]);
    },
    FLOW_TIMEOUT,
  );
});
