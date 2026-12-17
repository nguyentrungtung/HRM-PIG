import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

function sessionHandlers(permissions: string[], viewSensitive: boolean) {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, viewSensitive, permissions }],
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
    http.get(`${api}/companies/${COMPANY_ID}/notifications/unread-count`, () =>
      HttpResponse.json({ count: 0 }),
    ),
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

function renderImportPage(): void {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const router = createMemoryRouter(routes, { initialEntries: ['/employees/imports'] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

const sampleFile = (name: string): File =>
  new File(['xlsx'], name, {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });

function requireCard(heading: HTMLElement): HTMLElement {
  const card = heading.closest('.ant-card');
  if (!(card instanceof HTMLElement)) {
    throw new Error('Expected .ant-card ancestor');
  }
  return card;
}

function requireFileInput(container: HTMLElement): HTMLInputElement {
  const input = container.querySelector<HTMLInputElement>('input[type="file"]');
  if (!input) {
    throw new Error('Expected file input');
  }
  return input;
}

describe('opening salary & asset imports on EmployeeImportPage (AC4, AC5, AC6, TC-11)', () => {
  it(
    'shows salary & asset opening import panels for authorized HR, handles success and 422 row errors',
    async () => {
      server.use(
        ...sessionHandlers(
          ['EMPLOYEES:CREATE', 'PAYROLL:CREATE', 'SENSITIVE:VIEW', 'ASSETS:CREATE'],
          true,
        ),
        http.post(`${api}/companies/${COMPANY_ID}/employee-salaries/opening-imports`, () =>
          HttpResponse.json({ imported: 3 }),
        ),
        http.post(`${api}/companies/${COMPANY_ID}/assets/opening-imports`, () =>
          HttpResponse.json(
            {
              type: 'about:blank',
              title: 'Invalid rows',
              status: 422,
              code: 'COMMON_IMPORT_ROWS_INVALID',
              totalRows: 10,
              errors: [
                {
                  row: 4,
                  column: 'Mã nhân viên',
                  message: 'Không có nhân viên đang làm việc mã KHONG-CO',
                },
              ],
            },
            { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        ),
      );

      const user = userEvent.setup();
      renderImportPage();

      const salaryCard = requireCard(
        await screen.findByText('Nhập thông tin lương đầu kỳ', {}, FIRST_LOAD),
      );
      expect(within(salaryCard).getByRole('link', { name: /Tải file mẫu/ })).toHaveAttribute(
        'href',
        '/api/v1/salary-opening-import-template',
      );
      await user.upload(requireFileInput(salaryCard), sampleFile('luong.xlsx'));
      expect(await within(salaryCard).findByText('Đã nhập 3 dòng')).toBeInTheDocument();

      const assetCard = requireCard(screen.getByText('Nhập tài sản đang cấp phát đầu kỳ'));
      expect(within(assetCard).getByRole('link', { name: /Tải file mẫu/ })).toHaveAttribute(
        'href',
        '/api/v1/asset-opening-import-template',
      );
      await user.upload(requireFileInput(assetCard), sampleFile('tai-san.xlsx'));
      expect(
        await within(assetCard).findByText('Không có nhân viên đang làm việc mã KHONG-CO'),
      ).toBeInTheDocument();
      expect(within(assetCard).getByRole('button', { name: /Tải file lỗi/ })).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'hides salary opening import when SENSITIVE:VIEW is absent and hides asset import without ASSETS:CREATE',
    async () => {
      server.use(...sessionHandlers(['EMPLOYEES:CREATE', 'PAYROLL:CREATE'], false));

      renderImportPage();
      expect(
        await screen.findByRole('link', { name: /Tải file mẫu/ }, FIRST_LOAD),
      ).toBeInTheDocument();
      expect(screen.queryByText('Nhập thông tin lương đầu kỳ')).not.toBeInTheDocument();
      expect(screen.queryByText('Nhập tài sản đang cấp phát đầu kỳ')).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
