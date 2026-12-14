import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Contract, ContractRequest } from '../api/useContracts';
import type { Employee } from '../api/useEmployees';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const EMPLOYEE_ID = 'e-1';
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;

const employee: Employee = {
  id: EMPLOYEE_ID,
  code: 'PIG00001',
  companyId: COMPANY_ID,
  unitId: 'u-1',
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

const expiring: Contract = {
  id: 'c-1',
  companyId: COMPANY_ID,
  employeeId: EMPLOYEE_ID,
  number: 'HD-01',
  type: 'FIXED_TERM',
  startDate: '2025-07-01',
  endDate: '2026-06-30',
  status: 'EXPIRING',
  version: 0,
};

function backend(sent: ContractRequest[]): HttpHandler[] {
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
    // before /employees/:id, which would match this path too
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees/me`, () => HttpResponse.json(employee)),
    http.get(`${api}/employees/me/contracts`, () => HttpResponse.json([expiring])),
    http.get(`${api}/employees/:id`, () => HttpResponse.json(employee)),
    http.get(`${api}/employees/:id/contracts`, () => HttpResponse.json([expiring])),
    http.post(`${api}/employees/:id/contracts`, async ({ request }) => {
      sent.push((await request.json()) as ContractRequest);
      return HttpResponse.json(
        {
          type: 'about:blank',
          title: 'Error',
          status: 409,
          code: 'EMPLOYEE_CONTRACT_OVERLAP',
        },
        { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
      );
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

describe('contracts', () => {
  it(
    'validates the end date and shows the status',
    async () => {
      const sent: ContractRequest[] = [];
      server.use(...backend(sent));
      const user = userEvent.setup();
      renderAt(`/employees/${EMPLOYEE_ID}`);

      await user.click(await screen.findByRole('tab', { name: 'Hợp đồng' }, FIRST_LOAD));
      // AC4: the list labels the contract "Sắp hết hạn"
      expect(await screen.findByText('Sắp hết hạn')).toBeInTheDocument();
      expect(screen.getByText('HD-01')).toBeInTheDocument();

      // AC6: a fixed-term contract without an end date is refused at the end-date field
      await user.click(screen.getByRole('button', { name: /Thêm hợp đồng/ }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Số hợp đồng'), 'HD-02');
      await user.type(within(dialog).getByLabelText('Từ ngày'), '15/06/2026{Enter}');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(
        await within(dialog).findByText(
          'Hợp đồng thử việc / xác định thời hạn cần ngày kết thúc sau ngày bắt đầu',
        ),
      ).toBeInTheDocument();
      expect(sent).toHaveLength(0);

      // AC5: an overlapping contract is refused by the server
      await user.type(within(dialog).getByLabelText('Đến ngày'), '14/06/2027{Enter}');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(
        await screen.findByText('Nhân viên đã có hợp đồng hiệu lực trùng khoảng ngày này'),
      ).toBeInTheDocument();
      expect(sent[0]).toMatchObject({
        number: 'HD-02',
        type: 'FIXED_TERM',
        startDate: '2026-06-15',
        endDate: '2027-06-14',
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows my own contracts read-only',
    async () => {
      server.use(...backend([]));
      const user = userEvent.setup();
      renderAt('/me');

      // FR-06: "Hồ sơ của tôi" lists my contracts without edit actions
      await user.click(await screen.findByRole('tab', { name: 'Hợp đồng' }, FIRST_LOAD));
      expect(await screen.findByText('HD-01')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: /Thêm hợp đồng/ })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Sửa hợp đồng' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
