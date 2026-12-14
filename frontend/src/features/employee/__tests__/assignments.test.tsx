import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { TransferRequest, WorkAssignment } from '../api/useAssignments';
import type { Employee } from '../api/useEmployees';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const ACCOUNTING = '0190f0d6-0000-7000-8000-0000000000u1';
const SALES = '0190f0d6-0000-7000-8000-0000000000u2';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

const employee: Employee = {
  id: 'e-1',
  code: 'PIG00001',
  companyId: COMPANY_ID,
  unitId: ACCOUNTING,
  fullName: 'Nguyễn Văn An',
  dateOfBirth: '1990-05-01',
  gender: 'MALE',
  nationalId: '********0001',
  phone: '0912345678',
  email: 'an@congty.vn',
  hireDate: '2024-01-02',
  jobTitle: 'Kế toán viên',
  dependents: [],
  education: [],
  status: 'ACTIVE',
  sensitiveMasked: true,
  version: 0,
  customValues: {},
};

const first: WorkAssignment = {
  id: 'a-1',
  employeeId: 'e-1',
  kind: 'PRIMARY',
  unitId: ACCOUNTING,
  unitName: 'Kế toán',
  jobTitle: 'Kế toán viên',
  startDate: '2024-01-02',
  status: 'CURRENT',
  version: 0,
};

function unit(id: string, code: string, name: string) {
  return { id, companyId: COMPANY_ID, code, name, type: 'DEPARTMENT', parentId: null, version: 0 };
}

function backend(sent: TransferRequest[], history: WorkAssignment[]): HttpHandler[] {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions: ['EMPLOYEES:VIEW', 'EMPLOYEES:UPDATE'] }],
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
    http.get(`${api}/companies/:companyId/units`, () =>
      HttpResponse.json([unit(ACCOUNTING, 'KT', 'Kế toán'), unit(SALES, 'KD', 'Kinh doanh')]),
    ),
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    ),
    http.get(`${api}/employees/:id`, () => HttpResponse.json(employee)),
    http.get(`${api}/employees/:id/assignments`, () => HttpResponse.json(history)),
    http.post(`${api}/employees/:id/transfers`, async ({ request }) => {
      const body = (await request.json()) as TransferRequest;
      sent.push(body);
      const row: WorkAssignment = {
        id: 'a-2',
        employeeId: 'e-1',
        kind: 'PRIMARY',
        unitId: body.unitId,
        unitName: 'Kinh doanh',
        jobTitle: body.jobTitle,
        startDate: body.effectiveDate,
        status: 'PENDING',
        version: 0,
      };
      history.push(row);
      return HttpResponse.json(row, { status: 201 });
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

describe('work history', () => {
  it(
    'transfers an employee and shows the history',
    async () => {
      const sent: TransferRequest[] = [];
      server.use(...backend(sent, [{ ...first }]));
      const user = userEvent.setup();
      renderAt('/employees/e-1');

      await user.click(await screen.findByRole('tab', { name: 'Quá trình công tác' }, FIRST_LOAD));
      expect(await screen.findByText('Đang giữ')).toBeInTheDocument();

      // FR-05: a transfer starts from the current post and needs an effective date
      await user.click(screen.getByRole('button', { name: 'Điều chuyển' }));
      const dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByLabelText('Chức danh')).toHaveValue('Kế toán viên');
      await user.type(within(dialog).getByLabelText('Ngày hiệu lực'), '01/02/2099{Enter}');
      await user.click(within(dialog).getByRole('combobox', { name: 'Đơn vị' }));
      const options = await screen.findAllByTitle('Kinh doanh (KD)');
      const option = options.at(-1);
      if (!option) {
        throw new Error('no unit option');
      }
      await user.click(option);
      await user.clear(within(dialog).getByLabelText('Chức danh'));
      await user.type(within(dialog).getByLabelText('Chức danh'), 'Chuyên viên kinh doanh');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(sent[0]).toEqual({
          effectiveDate: '2099-02-01',
          unitId: SALES,
          jobTitle: 'Chuyên viên kinh doanh',
          managerId: null,
        });
      });
      // the future transfer waits for its day and can be cancelled
      expect(await screen.findByText('Chờ hiệu lực')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Huỷ điều chuyển' })).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
