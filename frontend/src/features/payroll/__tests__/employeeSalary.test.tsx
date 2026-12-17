import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import { EmployeeSalaryTab } from '../components/EmployeeSalaryTab';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';
const EMP_ID = '0190f0d6-0000-7000-8000-0000000000e1';
const FIRST_LOAD = { timeout: 10_000 };

const EMPLOYEE_RECORD = {
  id: EMP_ID,
  code: 'PIG00001',
  companyId: COMPANY_ID,
  unitId: UNIT_ID,
  fullName: 'Nguyễn Văn X',
  dateOfBirth: '1992-05-01',
  gender: 'MALE',
  nationalId: '012345678901',
  phone: '0912345678',
  email: 'x@congty.vn',
  hireDate: '2024-01-02',
  jobTitle: 'Chuyên viên',
  bankAccount: '0011223344',
  dependents: [],
  education: [],
  status: 'ACTIVE',
  sensitiveMasked: false,
  version: 0,
  customValues: {},
};

const SALARY_APR = {
  id: 'sal-2',
  companyId: COMPANY_ID,
  employeeId: EMP_ID,
  effectiveFrom: '2026-04-01',
  baseSalary: 12_000_000,
  insuranceSalary: 11_000_000,
  taxableAllowance: 1_500_000,
  nonTaxableAllowance: 730_000,
  allowanceDetail: 'Ăn trưa 730k',
  dependentsCount: 1,
  bankAccount: '0011223344',
  bankName: 'Vietcombank',
  bankBranch: 'Hà Nội',
  note: 'Điều chỉnh tháng 4',
  version: 0,
  createdAt: '2026-04-01T00:00:00Z',
  updatedAt: '2026-04-01T00:00:00Z',
};

const SALARY_JAN = {
  id: 'sal-1',
  companyId: COMPANY_ID,
  employeeId: EMP_ID,
  effectiveFrom: '2026-01-01',
  baseSalary: 10_000_000,
  insuranceSalary: 10_000_000,
  taxableAllowance: 1_000_000,
  nonTaxableAllowance: 0,
  allowanceDetail: null,
  dependentsCount: 0,
  bankAccount: null,
  bankName: null,
  bankBranch: null,
  note: null,
  version: 0,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

function baseHandlers(permissions: string[], viewSensitive: boolean) {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'acc-1',
        email: 'user@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, viewSensitive, permissions }],
        scope: {
          wholeGroup: false,
          companies: { [COMPANY_ID]: { wholeCompany: true, unitIds: [], self: false } },
        },
      }),
    ),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Công ty PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/units`, () =>
      HttpResponse.json([{ id: UNIT_ID, code: 'P1', name: 'Phòng A', type: 'DEPARTMENT' }]),
    ),
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees/${EMP_ID}`, () => HttpResponse.json(EMPLOYEE_RECORD)),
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

function renderRoute(path: string): void {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={qc}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('EmployeeSalaryTab & EmployeePage integration (AC2, TC-10)', () => {
  it('hides Lương tab completely and fires zero /salaries calls when SENSITIVE:VIEW is missing', async () => {
    let salaryCalls = 0;
    server.use(
      ...baseHandlers(['EMPLOYEES:VIEW', 'PAYROLL:VIEW', 'PAYROLL:CREATE'], false),
      http.get(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () => {
        salaryCalls += 1;
        return HttpResponse.json({ employeeId: EMP_ID, asOf: '2026-04-30', history: [] });
      }),
    );

    renderRoute(`/employees/${EMP_ID}`);
    expect(
      await screen.findByRole('heading', { name: /Nguyễn Văn X/ }, FIRST_LOAD),
    ).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Hồ sơ' })).toBeInTheDocument();
    expect(screen.queryByRole('tab', { name: 'Lương' })).not.toBeInTheDocument();
    expect(salaryCalls).toBe(0);
  });

  it('shows Lương tab for HR with SENSITIVE:VIEW and supports create & delete milestones', async () => {
    let history = [SALARY_APR, SALARY_JAN];
    server.use(
      ...baseHandlers(
        [
          'EMPLOYEES:VIEW',
          'PAYROLL:VIEW',
          'PAYROLL:CREATE',
          'PAYROLL:UPDATE',
          'PAYROLL:DELETE',
          'SENSITIVE:VIEW',
        ],
        true,
      ),
      http.get(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () =>
        HttpResponse.json({
          employeeId: EMP_ID,
          asOf: '2026-04-30',
          effective: history[0] ?? null,
          history,
        }),
      ),
      http.post(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () => {
        const created = {
          ...SALARY_APR,
          id: 'sal-3',
          effectiveFrom: '2026-06-01',
          baseSalary: 14_000_000,
        };
        history = [created, ...history];
        return HttpResponse.json(created, { status: 201 });
      }),
      http.put(
        `${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries/:salaryId`,
        ({ params }) => {
          history = history.map((item) =>
            item.id === params.salaryId ? { ...item, baseSalary: 15_000_000 } : item,
          );
          const updated = history.find((item) => item.id === params.salaryId);
          return HttpResponse.json(updated);
        },
      ),
      http.delete(
        `${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries/:salaryId`,
        ({ params }) => {
          history = history.filter((item) => item.id !== params.salaryId);
          return new HttpResponse(null, { status: 204 });
        },
      ),
    );

    const user = userEvent.setup();
    renderRoute(`/employees/${EMP_ID}`);
    const salaryTab = await screen.findByRole('tab', { name: 'Lương' }, FIRST_LOAD);
    await user.click(salaryTab);

    expect(await screen.findByText('Mức lương đang áp dụng')).toBeInTheDocument();
    expect(screen.getAllByText('12.000.000 đ').length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText('10.000.000 đ').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('Đang áp dụng')).toBeInTheDocument();

    // Open Add milestone modal and submit
    await user.click(screen.getByRole('button', { name: /Thêm mốc lương/ }));
    const dialog = await screen.findByRole('dialog');
    const baseInput = within(dialog).getByLabelText('Lương cơ bản');
    const insInput = within(dialog).getByLabelText('Lương đóng BH');
    await user.type(baseInput, '14000000');
    await user.type(insInput, '12000000');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    await waitFor(() => {
      expect(screen.getAllByText('14.000.000 đ').length).toBeGreaterThanOrEqual(1);
    });

    // Edit milestone
    const [firstEdit] = screen.getAllByRole('button', { name: 'Cập nhật mốc lương' });
    if (!firstEdit) throw new Error('Expected edit button');
    await user.click(firstEdit);
    const editDialog = await screen.findByRole('dialog');
    await user.click(within(editDialog).getByRole('button', { name: 'Lưu' }));
    await waitFor(() => {
      expect(screen.getAllByText('15.000.000 đ').length).toBeGreaterThanOrEqual(1);
    });

    // Delete milestone
    const [firstDelete] = screen.getAllByRole('button', { name: /Xoá mốc lương ngày/ });
    if (!firstDelete) throw new Error('Expected delete button');
    await user.click(firstDelete);
    const confirmDialog = await screen.findByRole('dialog');
    await user.click(within(confirmDialog).getByRole('button', { name: 'Xoá' }));
    await waitFor(() => {
      expect(screen.queryByText('15.000.000 đ')).not.toBeInTheDocument();
    });
  }, 20_000);

  it('renders empty and error states cleanly in EmployeeSalaryTab', async () => {
    server.use(
      ...baseHandlers(['PAYROLL:VIEW', 'SENSITIVE:VIEW'], true),
      http.get(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () =>
        HttpResponse.json({
          employeeId: EMP_ID,
          asOf: '2026-04-30',
          effective: null,
          history: [],
        }),
      ),
    );

    const qc1 = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const { unmount } = render(
      <AppProviders queryClient={qc1}>
        <EmployeeSalaryTab companyId={COMPANY_ID} employeeId={EMP_ID} />
      </AppProviders>,
    );
    expect(
      await screen.findByText('Nhân viên chưa có mốc lương nào được cấu hình.'),
    ).toBeInTheDocument();
    unmount();

    server.use(
      ...baseHandlers(['PAYROLL:VIEW', 'SENSITIVE:VIEW'], true),
      http.get(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () =>
        HttpResponse.json(
          { type: 'about:blank', title: 'Forbidden', status: 403, code: 'COMMON_FORBIDDEN' },
          { status: 403, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    const qc2 = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <AppProviders queryClient={qc2}>
        <EmployeeSalaryTab companyId={COMPANY_ID} employeeId={EMP_ID} />
      </AppProviders>,
    );
    expect(
      await screen.findByText('Bạn không có quyền thao tác chức năng tiền lương'),
    ).toBeInTheDocument();
  });

  it('shows create conflict error only in modal and clears it on close/reopen', async () => {
    server.use(
      ...baseHandlers(['PAYROLL:VIEW', 'PAYROLL:CREATE', 'SENSITIVE:VIEW'], true),
      http.get(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () =>
        HttpResponse.json({
          employeeId: EMP_ID,
          asOf: '2026-04-30',
          effective: SALARY_APR,
          history: [SALARY_APR],
        }),
      ),
      http.post(`${api}/companies/${COMPANY_ID}/employees/${EMP_ID}/salaries`, () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Conflict',
            status: 409,
            code: 'PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    const user = userEvent.setup();
    const qc = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    });
    render(
      <AppProviders queryClient={qc}>
        <EmployeeSalaryTab companyId={COMPANY_ID} employeeId={EMP_ID} />
      </AppProviders>,
    );
    expect(await screen.findByText('Mức lương đang áp dụng')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Thêm mốc lương/ }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Lương cơ bản'), '12000000');
    await user.type(within(dialog).getByLabelText('Lương đóng BH'), '11000000');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    const dupMsg = 'Nhân viên đã có mốc lương cho ngày hiệu lực này';
    expect(await within(dialog).findByText(dupMsg)).toBeInTheDocument();
    expect(screen.getAllByText(dupMsg)).toHaveLength(1);

    await user.click(within(dialog).getByRole('button', { name: 'Huỷ' }));
    await waitFor(() => {
      expect(screen.queryByText(dupMsg)).not.toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Thêm mốc lương/ }));
    const reopened = await screen.findByRole('dialog');
    expect(within(reopened).queryByText(dupMsg)).not.toBeInTheDocument();
  });
});
