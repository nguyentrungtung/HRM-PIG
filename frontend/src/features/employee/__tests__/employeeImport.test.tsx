import { QueryClient } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { EmployeeImportJob } from '../api/useEmployeeImport';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

function job(overrides: Partial<EmployeeImportJob>): EmployeeImportJob {
  return {
    id: 'job-1',
    companyId: COMPANY_ID,
    fileName: 'ho-so.xlsx',
    status: 'QUEUED',
    totalRows: 1200,
    processedRows: 0,
    createdCount: 0,
    errors: [],
    createdAt: '2026-12-13T08:00:00Z',
    finishedAt: null,
    ...overrides,
  };
}

function backend(polls: EmployeeImportJob[], upload?: () => Response): HttpHandler[] {
  let i = 0;
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions: ['EMPLOYEES:VIEW', 'EMPLOYEES:CREATE'] }],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Công ty PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [6, 7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
    http.post(`${api}/employees/imports`, () =>
      upload ? upload() : HttpResponse.json(job({}), { status: 202 }),
    ),
    http.get(`${api}/employees/imports/:id`, () => {
      const next = polls[Math.min(i, polls.length - 1)];
      i += 1;
      return HttpResponse.json(next);
    }),
  ];
}

const server = setupServer();
beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderAt(path: string): void {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

function fileInput(): HTMLInputElement {
  const input = document.querySelector<HTMLInputElement>('input[type="file"]');
  if (!input) {
    throw new Error('no file input');
  }
  return input;
}

const file = (): File =>
  new File(['xlsx'], 'ho-so.xlsx', {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });

describe('employee import', () => {
  it(
    'shows progress then result',
    async () => {
      server.use(
        ...backend([
          job({ status: 'RUNNING', processedRows: 600 }),
          job({ status: 'SUCCEEDED', processedRows: 1200, createdCount: 1200 }),
        ]),
      );
      const user = userEvent.setup();
      renderAt('/employees/imports');

      expect(await screen.findByRole('link', { name: /Tải file mẫu/ }, FIRST_LOAD)).toHaveAttribute(
        'href',
        '/api/v1/employees/import-template',
      );
      await user.upload(fileInput(), file());

      // AC1: progress while it runs, then "Đã nhập 1.200 dòng"
      expect(await screen.findByText('Đang nhập 600/1200 dòng…')).toBeInTheDocument();
      expect(
        await screen.findByText('Đã nhập 1.200 dòng', {}, { timeout: 5000 }),
      ).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'lists the errors of a refused file',
    async () => {
      server.use(
        ...backend([
          job({
            status: 'FAILED',
            errors: [
              { row: 15, column: 'CCCD', message: 'Bắt buộc nhập' },
              { row: 40, column: 'Email', message: 'Email đã được dùng' },
            ],
          }),
        ]),
      );
      const user = userEvent.setup();
      renderAt('/employees/imports');
      await screen.findByRole('link', { name: /Tải file mẫu/ }, FIRST_LOAD);
      await user.upload(fileInput(), file());

      // AC2: nothing imported, report by row and column
      expect(await screen.findByText('Không nhập dòng nào: có 2 lỗi cần sửa')).toBeInTheDocument();
      expect(screen.getByText('CCCD')).toBeInTheDocument();
      expect(screen.getByText('Email đã được dùng')).toBeInTheDocument();
      expect(screen.getByRole('link', { name: /Tải báo cáo lỗi/ })).toHaveAttribute(
        'href',
        '/api/v1/employees/imports/job-1/errors',
      );
    },
    FLOW_TIMEOUT,
  );

  it(
    'names the missing columns of a wrong file',
    async () => {
      server.use(
        ...backend([], () =>
          HttpResponse.json(
            {
              type: 'about:blank',
              title: 'Error',
              status: 422,
              code: 'EMPLOYEE_IMPORT_COLUMNS',
              missingColumns: ['CCCD', 'Email'],
            },
            { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        ),
      );
      const user = userEvent.setup();
      renderAt('/employees/imports');
      await screen.findByRole('link', { name: /Tải file mẫu/ }, FIRST_LOAD);
      await user.upload(fileInput(), file());

      // AC3
      expect(
        await screen.findByText('File không đúng mẫu, thiếu cột: CCCD, Email'),
      ).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
