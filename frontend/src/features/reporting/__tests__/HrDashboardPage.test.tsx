import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { HomePage } from '../../../app/HomePage';
import { AppProviders } from '../../../app/providers';
import type { CurrentAccount } from '../../identity';
import { HrDashboardPage } from '../pages/HrDashboardPage';

const api = `${window.location.origin}/api/v1`;
const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const COMPANY_B = '0190f0d6-0000-7000-8000-0000000000c2';
const UNIT_SALES = '0190f0d6-0000-7000-8000-0000000000u1';
const UNIT_TECH = '0190f0d6-0000-7000-8000-0000000000u2';
const EMP_1 = '0190f0d6-0000-7000-8000-0000000000e1';
const REQ_1 = '0190f0d6-0000-7000-8000-0000000000r1';

const hrPermissions = [
  'REPORTS:VIEW',
  'EMPLOYEES:VIEW',
  'EMPLOYEES:CREATE',
  'DOCUMENTS:VIEW',
  'REQUESTS:VIEW',
  'REQUESTS:APPROVE',
];

let me: CurrentAccount = {
  id: '0190f0d6-0000-7000-8000-000000000001',
  email: 'hr@example.com',
  systemAdmin: false,
  companies: [{ companyId: COMPANY_A, permissions: hrPermissions }],
  scope: { wholeGroup: false, companies: {} },
};

const fullDashboard = {
  month: '2027-03',
  periodStart: '2027-03-01',
  periodEnd: '2027-03-31',
  asOf: '2027-03-15',
  today: '2027-03-15',
  scope: 'COMPANY',
  companyId: COMPANY_A,
  unitId: null,
  kpis: {
    opening: 20,
    joined: 3,
    left: 1,
    closing: 22,
    turnoverRatePct: 4.76,
  },
  unitBreakdown: [
    { unitId: UNIT_SALES, unitCode: 'KD', unitName: 'Phòng Kinh doanh', count: 14 },
    { unitId: UNIT_TECH, unitCode: 'KT', unitName: 'Phòng Kỹ thuật', count: 8 },
  ],
  genderBreakdown: { male: 12, female: 9, other: 1 },
  contractBreakdown: { probation: 2, fixedTerm: 10, indefinite: 9, noContract: 1 },
  expiringContracts: {
    totalCount: 2,
    items: [
      {
        contractId: '0190f0d6-0000-7000-8000-000000000101',
        employeeId: EMP_1,
        employeeCode: 'PIG001',
        employeeName: 'Nguyễn Văn Một',
        contractNumber: 'HD-001',
        endDate: '2027-03-25',
        daysRemaining: 10,
      },
    ],
  },
  expiringDocuments: {
    accessible: true,
    totalCount: 1,
    items: [
      {
        documentId: '0190f0d6-0000-7000-8000-000000000201',
        employeeId: EMP_1,
        employeeName: 'Nguyễn Văn Một',
        docTypeName: 'Chứng chỉ',
        originalName: 'chung-chi-java.pdf',
        sensitive: false,
        canAccess: true,
        expiresAt: '2027-03-27',
        daysRemaining: 12,
      },
    ],
  },
  birthdays: {
    totalCount: 1,
    items: [
      {
        employeeId: EMP_1,
        employeeCode: 'PIG001',
        fullName: 'Nguyễn Văn Một',
        unitId: UNIT_SALES,
        unitName: 'Phòng Kinh doanh',
        birthMonth: 3,
        birthDay: 18,
      },
    ],
  },
  pendingRequests: {
    accessible: true,
    totalCount: 3,
    items: [
      {
        requestId: REQ_1,
        employeeId: EMP_1,
        submitterName: 'Nguyễn Văn Một',
        typeName: 'Nghỉ phép năm',
        status: 'PENDING',
        fromDate: '2027-03-20',
        toDate: '2027-03-21',
        submittedAt: '2027-03-14T08:00:00Z',
      },
    ],
  },
  monthlyTrend: [
    { month: '2026-10', opening: 17, joined: 2, left: 0, closing: 19, turnoverRatePct: 0 },
    { month: '2026-11', opening: 19, joined: 1, left: 1, closing: 19, turnoverRatePct: 5.26 },
    { month: '2026-12', opening: 19, joined: 1, left: 0, closing: 20, turnoverRatePct: 0 },
    { month: '2027-01', opening: 20, joined: 1, left: 1, closing: 20, turnoverRatePct: 5 },
    { month: '2027-02', opening: 20, joined: 0, left: 0, closing: 20, turnoverRatePct: 0 },
    { month: '2027-03', opening: 20, joined: 3, left: 1, closing: 22, turnoverRatePct: 4.76 },
  ],
};

const seenRequests: string[] = [];

const server = setupServer(
  http.get(`${api}/auth/me`, () => HttpResponse.json(me)),
  http.get(`${api}/companies`, () =>
    HttpResponse.json([
      {
        id: COMPANY_A,
        code: 'PIG1',
        name: 'Công ty A',
        employeeCodePrefix: 'PIG1',
        weeklyDaysOff: [6, 7],
        approvalReminderHours: 24,
        version: 0,
      },
      {
        id: COMPANY_B,
        code: 'PIG2',
        name: 'Công ty B',
        employeeCodePrefix: 'PIG2',
        weeklyDaysOff: [6, 7],
        approvalReminderHours: 24,
        version: 0,
      },
    ]),
  ),
  http.get(`${api}/companies/${COMPANY_A}/units`, () =>
    HttpResponse.json([
      {
        id: UNIT_SALES,
        companyId: COMPANY_A,
        parentId: null,
        code: 'KD',
        name: 'Phòng Kinh doanh',
        type: 'DEPARTMENT',
      },
      {
        id: UNIT_TECH,
        companyId: COMPANY_A,
        parentId: null,
        code: 'KT',
        name: 'Phòng Kỹ thuật',
        type: 'DEPARTMENT',
      },
    ]),
  ),
  http.get(`${api}/reports/dashboard`, ({ request }) => {
    seenRequests.push(request.url);
    return HttpResponse.json(fullDashboard);
  }),
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  seenRequests.length = 0;
  window.localStorage.clear();
  me = {
    id: '0190f0d6-0000-7000-8000-000000000001',
    email: 'hr@example.com',
    systemAdmin: false,
    companies: [{ companyId: COMPANY_A, permissions: hrPermissions }],
    scope: { wholeGroup: false, companies: {} },
  };
});
afterAll(() => {
  server.close();
});

function renderDashboard(): void {
  const router = createMemoryRouter([{ path: '/', element: <HrDashboardPage /> }], {
    initialEntries: ['/'],
  });
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

function renderHome(): void {
  const router = createMemoryRouter([{ path: '/', element: <HomePage /> }], {
    initialEntries: ['/'],
  });
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('HrDashboardPage (TASK-077)', () => {
  it('rendersCompanyDashboardMetricsAndLists', async () => {
    renderHome();

    expect(await screen.findByText('+2 so với đầu kỳ (20)')).toBeInTheDocument();
    expect(screen.getAllByText('22').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('Tổng quan nhân sự')).toBeInTheDocument();
    expect(screen.getAllByText('4.76%').length).toBeGreaterThanOrEqual(1);
    expect(
      screen.getByRole('heading', { name: 'Xu hướng biến động nhân sự 6 tháng' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('img', { name: 'Biểu đồ cột ngang cơ cấu nhân sự theo đơn vị' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('img', { name: 'Biểu đồ vòng tròn cơ cấu nhân sự theo giới tính' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('img', { name: 'Biểu đồ vòng tròn cơ cấu nhân sự theo loại hợp đồng' }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('img', {
        name: 'Biểu đồ kết hợp biến động nhân sự 6 tháng gồm số vào tháng, nghỉ tháng và tổng nhân sự cuối kỳ',
      }),
    ).toBeInTheDocument();
    expect(screen.getByText(/HD-001/)).toBeInTheDocument();
    expect(screen.getByText('chung-chi-java.pdf')).toBeInTheDocument();
    expect(screen.getByText('18/03')).toBeInTheDocument();
    expect(screen.getByText('Nghỉ phép năm')).toBeInTheDocument();
  });

  it('capsUnitBreakdownToTop8AndTogglesShowAll', async () => {
    const user = userEvent.setup();
    const tenUnits = Array.from({ length: 10 }, (_, idx) => ({
      unitId: `0190f0d6-0000-7000-8000-0000000000a${String(idx)}`,
      unitCode: `DV${String(idx + 1)}`,
      unitName: `Đơn vị số ${String(idx + 1)}`,
      count: 20 - idx,
    }));
    server.use(
      http.get(`${api}/reports/dashboard`, () =>
        HttpResponse.json({
          ...fullDashboard,
          unitBreakdown: tenUnits,
        }),
      ),
    );

    renderDashboard();

    expect(await screen.findByRole('link', { name: /Đơn vị số 1 \(DV1\)/ })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Đơn vị số 8 \(DV8\)/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Đơn vị số 9 \(DV9\)/ })).not.toBeInTheDocument();
    expect(screen.getByText('Khác (2 đơn vị) (23)')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Xem tất cả (10)' }));
    expect(screen.getByRole('link', { name: /Đơn vị số 9 \(DV9\)/ })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Đơn vị số 10 \(DV10\)/ })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Thu gọn' }));
    expect(screen.queryByRole('link', { name: /Đơn vị số 10 \(DV10\)/ })).not.toBeInTheDocument();
  });

  it('rendersUnitScopedDashboardAndHidesInaccessibleDocuments', async () => {
    me = {
      id: '0190f0d6-0000-7000-8000-000000000002',
      email: 'manager@example.com',
      systemAdmin: false,
      companies: [
        {
          companyId: COMPANY_A,
          permissions: ['REPORTS:VIEW', 'EMPLOYEES:VIEW', 'REQUESTS:VIEW', 'REQUESTS:APPROVE'],
        },
      ],
      scope: {
        wholeGroup: false,
        companies: { [COMPANY_A]: { wholeCompany: false, unitIds: [UNIT_SALES], self: false } },
      },
    };
    server.use(
      http.get(`${api}/reports/dashboard`, () =>
        HttpResponse.json({
          ...fullDashboard,
          scope: 'UNIT',
          kpis: { opening: 14, joined: 0, left: 0, closing: 14, turnoverRatePct: 0 },
          unitBreakdown: [
            { unitId: UNIT_SALES, unitCode: 'KD', unitName: 'Phòng Kinh doanh', count: 14 },
          ],
          expiringDocuments: { accessible: false, totalCount: 0, items: [] },
        }),
      ),
    );

    renderDashboard();

    expect(await screen.findByText('Phạm vi: Đơn vị')).toBeInTheDocument();
    expect(screen.getByText('Bạn không có quyền xem giấy tờ sắp hết hạn')).toBeInTheDocument();
    expect(screen.queryByText('chung-chi-java.pdf')).not.toBeInTheDocument();
  });

  it('blocksUnauthorizedOrRendersHomeFallback', async () => {
    me = {
      id: '0190f0d6-0000-7000-8000-000000000003',
      email: 'employee@example.com',
      systemAdmin: false,
      companies: [{ companyId: COMPANY_A, permissions: ['EMPLOYEES:VIEW', 'REQUESTS:CREATE'] }],
      scope: { wholeGroup: false, companies: {} },
    };

    renderHome();

    expect(await screen.findByRole('heading', { name: 'Trang chủ' })).toBeInTheDocument();
    expect(screen.queryByText('Tổng quan nhân sự')).not.toBeInTheDocument();
    expect(seenRequests).toHaveLength(0);
  });

  it('rendersEmptyStateWhenCompanyHasNoEmployees', async () => {
    server.use(
      http.get(`${api}/reports/dashboard`, () =>
        HttpResponse.json({
          ...fullDashboard,
          kpis: { opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
          unitBreakdown: [],
          genderBreakdown: { male: 0, female: 0, other: 0 },
          contractBreakdown: { probation: 0, fixedTerm: 0, indefinite: 0, noContract: 0 },
          expiringContracts: { totalCount: 0, items: [] },
          expiringDocuments: { accessible: true, totalCount: 0, items: [] },
          birthdays: { totalCount: 0, items: [] },
          pendingRequests: { accessible: true, totalCount: 0, items: [] },
          monthlyTrend: [
            { month: '2026-10', opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
            { month: '2026-11', opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
            { month: '2026-12', opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
            { month: '2027-01', opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
            { month: '2027-02', opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
            { month: '2027-03', opening: 0, joined: 0, left: 0, closing: 0, turnoverRatePct: 0 },
          ],
        }),
      ),
    );

    renderDashboard();

    expect(await screen.findByText('Chưa có dữ liệu nhân sự trong kỳ đã chọn')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Thêm nhân viên' })).toHaveAttribute(
      'href',
      '/employees/new',
    );
  });

  it('navigatesPermissionAwareDrillDownLinksSupportsGroupToggleAndUiStates', async () => {
    const user = userEvent.setup();
    me = {
      id: '0190f0d6-0000-7000-8000-000000000004',
      email: 'group@example.com',
      systemAdmin: false,
      companies: [{ companyId: COMPANY_A, permissions: hrPermissions }],
      scope: { wholeGroup: true, companies: {} },
    };

    // 1. Loading skeleton then loaded state
    server.use(
      http.get(`${api}/reports/dashboard`, async ({ request }) => {
        seenRequests.push(request.url);
        await delay(50);
        return HttpResponse.json(fullDashboard);
      }),
    );
    renderDashboard();

    expect(await screen.findByText(/HD-001/)).toBeInTheDocument();

    // Verify permission-aware links when all permissions are held
    expect(screen.getByRole('link', { name: 'Tổng nhân sự' })).toHaveAttribute(
      'href',
      '/employees',
    );
    expect(screen.getByRole('link', { name: 'Vào tháng' })).toHaveAttribute(
      'href',
      '/reports/headcount',
    );
    expect(screen.getByRole('link', { name: /Phòng Kinh doanh/ })).toHaveAttribute(
      'href',
      `/directory?unitId=${UNIT_SALES}&companyId=${COMPANY_A}`,
    );
    expect(screen.getByRole('link', { name: /Xem tất cả hợp đồng/i })).toHaveAttribute(
      'href',
      '/contracts/expiring',
    );
    expect(screen.getByRole('link', { name: /Xem tất cả giấy tờ/i })).toHaveAttribute(
      'href',
      '/documents/expiring',
    );
    expect(screen.getByRole('link', { name: /Xem tất cả đơn chờ duyệt/i })).toHaveAttribute(
      'href',
      '/requests/pending-approval',
    );
    expect(screen.getAllByRole('link', { name: 'Nguyễn Văn Một' })[0]).toHaveAttribute(
      'href',
      `/employees/${EMP_1}`,
    );
    expect(screen.getByRole('link', { name: 'Nghỉ phép năm' })).toHaveAttribute(
      'href',
      `/requests/${REQ_1}`,
    );

    // 2. Toggle "Toàn tập đoàn" -> hides unit filter and omits companyId
    const groupToggle = screen.getByRole('button', { name: 'Toàn tập đoàn' });
    await user.click(groupToggle);

    await waitFor(() => {
      const lastUrl = seenRequests.at(-1) ?? '';
      expect(lastUrl).not.toContain('companyId=');
    });
    expect(screen.queryByRole('combobox', { name: 'Đơn vị' })).not.toBeInTheDocument();
    expect(await screen.findByText(/HD-001/)).toBeInTheDocument();

    // 3. Click Refresh ("Làm mới")
    const beforeRefreshCount = seenRequests.length;
    await user.click(screen.getByRole('button', { name: /Làm mới/ }));
    await waitFor(() => {
      expect(seenRequests.length).toBeGreaterThan(beforeRefreshCount);
    });
    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Làm mới/ })).not.toHaveClass('ant-btn-loading');
    });

    // 4. Error banner when API fails with 500
    server.use(
      http.get(`${api}/reports/dashboard`, () =>
        HttpResponse.json({ status: 500, title: 'Internal Error' }, { status: 500 }),
      ),
    );
    await user.click(screen.getByRole('button', { name: /Làm mới/ }));
    expect(
      await screen.findByText('Không tải được dữ liệu báo cáo, vui lòng thử lại'),
    ).toBeInTheDocument();
  });

  it('rendersPlainTextWhenMissingDestinationPermissions', async () => {
    me = {
      id: '0190f0d6-0000-7000-8000-000000000005',
      email: 'reports.only@example.com',
      systemAdmin: false,
      companies: [{ companyId: COMPANY_A, permissions: ['REPORTS:VIEW'] }],
      scope: { wholeGroup: false, companies: {} },
    };

    renderDashboard();

    expect(await screen.findByText(/HD-001/)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Tổng nhân sự' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Nguyễn Văn Một' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Xem tất cả hợp đồng/i })).not.toBeInTheDocument();
  });
});
