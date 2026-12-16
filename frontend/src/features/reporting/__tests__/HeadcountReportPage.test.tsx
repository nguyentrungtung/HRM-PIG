import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import type { CurrentAccount } from '../../identity';
import { HeadcountReportPage } from '../pages/HeadcountReportPage';

const api = `${window.location.origin}/api/v1`;
const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const COMPANY_B = '0190f0d6-0000-7000-8000-0000000000c2';

let me: CurrentAccount = {
  id: '0190f0d6-0000-7000-8000-000000000001',
  email: 'group.hr@example.com',
  systemAdmin: false,
  companies: [{ companyId: COMPANY_A, permissions: ['REPORTS:VIEW'] }],
  scope: { wholeGroup: true, companies: {} },
};

const groupReport = {
  month: '2027-03',
  periodStart: '2027-03-01',
  periodEnd: '2027-03-31',
  asOf: '2027-03-31',
  scope: 'GROUP',
  companies: [
    {
      companyId: COMPANY_A,
      companyCode: 'PIG1',
      companyName: 'Công ty A',
      companyStatus: 'ACTIVE',
      opening: 10,
      joined: 2,
      left: 1,
      closing: 11,
      turnoverRatePct: 9.52,
      expiringContracts: 2,
      contracts: { probation: 2, fixedTerm: 4, indefinite: 3, noContract: 2 },
    },
    {
      companyId: COMPANY_B,
      companyCode: 'PIG2',
      companyName: 'Công ty B',
      companyStatus: 'INACTIVE',
      opening: 3,
      joined: 0,
      left: 1,
      closing: 2,
      turnoverRatePct: 40.0,
      expiringContracts: 0,
      contracts: { probation: 0, fixedTerm: 1, indefinite: 1, noContract: 0 },
    },
  ],
  groupTotal: {
    companyId: null,
    companyCode: null,
    companyName: 'Tổng tập đoàn',
    companyStatus: null,
    opening: 13,
    joined: 2,
    left: 2,
    closing: 13,
    turnoverRatePct: 15.38,
    expiringContracts: 2,
    contracts: { probation: 2, fixedTerm: 5, indefinite: 4, noContract: 2 },
  },
};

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
    ]),
  ),
  http.get(`${api}/reports/headcount`, () => HttpResponse.json(groupReport)),
  http.get(`${api}/reports/headcount/companies/${COMPANY_A}/units`, () =>
    HttpResponse.json([
      {
        unitId: '0190f0d6-0000-7000-8000-0000000000u1',
        unitCode: 'IT',
        unitName: 'Phòng Kỹ thuật',
        parentId: null,
        opening: 10,
        joined: 2,
        left: 1,
        closing: 11,
        turnoverRatePct: 9.52,
        expiringContracts: 2,
        contracts: { probation: 2, fixedTerm: 4, indefinite: 3, noContract: 2 },
      },
    ]),
  ),
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  me = {
    id: '0190f0d6-0000-7000-8000-000000000001',
    email: 'group.hr@example.com',
    systemAdmin: false,
    companies: [{ companyId: COMPANY_A, permissions: ['REPORTS:VIEW'] }],
    scope: { wholeGroup: true, companies: {} },
  };
});
afterAll(() => {
  server.close();
});

function renderPage(): void {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  render(
    <AppProviders queryClient={queryClient}>
      <HeadcountReportPage />
    </AppProviders>,
  );
}

describe('HeadcountReportPage', () => {
  it('rendersCompaniesAndGroupTotalForGroupScope', async () => {
    renderPage();

    expect(await screen.findByText('Công ty A')).toBeInTheDocument();
    expect(screen.getByText('Công ty B')).toBeInTheDocument();
    expect(screen.getByText('Ngừng hoạt động')).toBeInTheDocument();
    expect(screen.getByText('Tổng tập đoàn')).toBeInTheDocument();
    expect(screen.getByText('Phạm vi: Toàn tập đoàn')).toBeInTheDocument();
  });

  it('hidesGroupTotalForSingleCompanyScope', async () => {
    me = {
      id: '0190f0d6-0000-7000-8000-000000000002',
      email: 'hr.a@example.com',
      systemAdmin: false,
      companies: [{ companyId: COMPANY_A, permissions: ['REPORTS:VIEW'] }],
      scope: { wholeGroup: false, companies: {} },
    };
    server.use(
      http.get(`${api}/reports/headcount`, () =>
        HttpResponse.json({
          month: '2027-03',
          periodStart: '2027-03-01',
          periodEnd: '2027-03-31',
          asOf: '2027-03-31',
          scope: 'COMPANY',
          companies: [groupReport.companies[0]],
          groupTotal: null,
        }),
      ),
    );

    renderPage();

    expect(await screen.findByText('Công ty A')).toBeInTheDocument();
    expect(screen.queryByText('Tổng tập đoàn')).not.toBeInTheDocument();
    expect(screen.queryByText('Công ty B')).not.toBeInTheDocument();
    expect(screen.getByText('Phạm vi: Công ty')).toBeInTheDocument();
  });

  it('rendersNoContractColumnTurnoverRateAndResponsiveTable', async () => {
    const user = userEvent.setup();
    let exported = false;
    server.use(
      http.get(`${api}/reports/headcount/export`, () => {
        exported = true;
        return new HttpResponse(new Uint8Array([80, 75, 3, 4]), {
          status: 200,
          headers: {
            'Content-Type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
          },
        });
      }),
    );

    renderPage();

    expect(await screen.findByRole('columnheader', { name: 'Chưa có HĐ' })).toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Tỉ lệ nghỉ việc (%)' })).toBeInTheDocument();
    expect(await screen.findByText('9.52%')).toBeInTheDocument();
    expect(screen.getByText('15.38%')).toBeInTheDocument();

    // Expand company A row to drill down into unit breakdown
    const expandButtons = screen.getAllByRole('button', { name: /Mở rộng dòng|Expand row/i });
    const firstExpand = expandButtons[0];
    expect(firstExpand).toBeDefined();
    if (firstExpand) {
      await user.click(firstExpand);
    }
    expect(await screen.findByText('Phòng Kỹ thuật (IT)')).toBeInTheDocument();

    // Export 2-sheet Excel
    await user.click(screen.getByRole('button', { name: /Xuất Excel/i }));
    await waitFor(() => {
      expect(exported).toBe(true);
    });
    expect(
      await screen.findByText('Đã xuất báo cáo nhân sự hợp nhất (2 sheet)'),
    ).toBeInTheDocument();
  });
});
