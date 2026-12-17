import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { OvertimeRatesTab } from '../components/OvertimeRatesTab';
import { TaxTablesPage } from '../pages/TaxTablesPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
type Handler = (path: string, url: URL, method: string, bodyText: string) => Response | undefined;

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function problem(status: number, code: string): Response {
  return new Response(JSON.stringify({ status, code }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  });
}

function meResponse(
  permissions = ['PAYROLL:VIEW', 'PAYROLL:CREATE', 'PAYROLL:UPDATE', 'PAYROLL:DELETE'],
): Response {
  return json({
    id: 'acc-1',
    email: 'hr@hrm.local',
    systemAdmin: false,
    companies: [
      {
        companyId: COMPANY_ID,
        roleId: 'role-hr',
        roleName: 'HR',
        scope: 'COMPANY',
        unitId: null,
        viewSensitive: true,
        permissions,
      },
    ],
    scope: {
      wholeGroup: false,
      companies: { [COMPANY_ID]: { wholeCompany: true, unitIds: [], self: false } },
    },
  });
}

async function parseCall(input: RequestInfo | URL, init?: RequestInit) {
  const rawUrl =
    typeof input === 'string' ? input : input instanceof Request ? input.url : String(input);
  const url = new URL(rawUrl, 'http://localhost');
  const method = (input instanceof Request ? input.method : (init?.method ?? 'GET')).toUpperCase();
  const bodyText =
    input instanceof Request
      ? await input.clone().text()
      : typeof init?.body === 'string'
        ? init.body
        : '';
  return { path: url.pathname.replace(/^\/api\/v1/, ''), url, method, bodyText };
}

function mockFetch(handlers: readonly Handler[], permissions?: string[]): void {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const { path, url, method, bodyText } = await parseCall(input, init);
    if (path === '/auth/csrf') return new Response(null, { status: 204 });
    if (path === '/auth/me') return meResponse(permissions);
    if (path === '/companies') {
      return json([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Công ty PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]);
    }
    for (const h of handlers) {
      const res = h(path, url, method, bodyText);
      if (res) return res;
    }
    return json({ detail: `Unhandled ${method} ${path}` }, 404);
  });
}

function renderTaxPage(): void {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <AppProviders queryClient={client}>
      <MemoryRouter initialEntries={[paths.payrollTaxTables]}>
        <Routes>
          <Route path={paths.payrollTaxTables} element={<TaxTablesPage />} />
        </Routes>
      </MemoryRouter>
    </AppProviders>,
  );
}

const TABLES = [
  {
    id: 'tt-ins',
    companyId: COMPANY_ID,
    tableType: 'INSURANCE',
    effectiveFrom: '2026-01-01',
    note: 'BH 2026',
    insurance: {
      items: [
        { code: 'BHXH', employeeRatePct: 8, capAmount: 46800000 },
        { code: 'BHYT', employeeRatePct: 1.5, capAmount: 46800000 },
        { code: 'BHTN', employeeRatePct: 1, capAmount: 99200000 },
      ],
    },
    pit: null,
    familyDeduction: null,
    version: 0,
    updatedAt: '2026-01-01T00:00:00Z',
  },
  {
    id: 'tt-ded',
    companyId: COMPANY_ID,
    tableType: 'FAMILY_DEDUCTION',
    effectiveFrom: '2026-07-01',
    note: 'Giảm trừ mới',
    insurance: null,
    pit: null,
    familyDeduction: { selfDeduction: 15500000, dependentDeduction: 6200000 },
    version: 0,
    updatedAt: '2026-07-01T00:00:00Z',
  },
];

describe('payroll tax tables & overtime UI', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('shows effective tables preview (AC6), handles PIT overlap error (AC7), and deletes via confirm', async () => {
    const user = userEvent.setup();
    const deleted: string[] = [];

    mockFetch([
      (path, url, method) =>
        path.endsWith('/payroll-tax-tables/effective') && method === 'GET'
          ? json({
              month: url.searchParams.get('month') ?? '2026-07',
              insurance: TABLES[0],
              pit: null,
              familyDeduction: TABLES[1],
            })
          : undefined,
      (path, url, method) => {
        if (!path.endsWith('/payroll-tax-tables') || method !== 'GET') return undefined;
        const type = url.searchParams.get('tableType');
        return json(type ? TABLES.filter((t) => t.tableType === type) : TABLES);
      },
      (path, _u, method) =>
        path.endsWith('/payroll-tax-tables') && method === 'POST'
          ? problem(422, 'PAYROLL_TAX_BRACKET_OVERLAP')
          : undefined,
      (path, _u, method) => {
        if (!path.includes('/payroll-tax-tables/') || method !== 'DELETE') return undefined;
        deleted.push(path);
        return new Response(null, { status: 204 });
      },
      (path, _u, method) =>
        path.endsWith('/payroll-overtime-rates') && method === 'GET'
          ? json({
              companyId: COMPANY_ID,
              weekdayRate: 150,
              weeklyOffRate: 200,
              holidayRate: 300,
              version: 0,
            })
          : undefined,
    ]);

    renderTaxPage();

    expect(await screen.findByText(/15\.500\.000 đ/)).toBeInTheDocument();
    await user.click(screen.getByRole('tab', { name: /Biểu thuế TNCN/i }));
    await user.click(screen.getByRole('button', { name: /Thêm mốc hiệu lực/i }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: /Lưu/i }));
    expect(await within(dialog).findByText(/chồng khoảng thu nhập/i)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: /Huỷ/i }));

    await user.click(screen.getByRole('tab', { name: /Giảm trừ gia cảnh/i }));
    expect(await screen.findByText('Giảm trừ mới')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Xoá bảng/i }));
    const confirmDialog = await screen.findByRole('dialog');
    await user.click(within(confirmDialog).getByRole('button', { name: 'Xoá' }));
    await waitFor(() => {
      expect(deleted).toHaveLength(1);
    });
  });

  it('creates family deduction milestone and saves overtime rates', async () => {
    const user = userEvent.setup();
    let createdBody: Record<string, unknown> | null = null;
    let savedOtBody: Record<string, unknown> | null = null;

    mockFetch([
      (path, _u, method) => {
        if (path.endsWith('/payroll-tax-tables/effective') && method === 'GET') {
          return json({ month: '2026-07', insurance: null, pit: null, familyDeduction: null });
        }
        if (path.endsWith('/payroll-tax-tables') && method === 'GET') return json([]);
        if (path.endsWith('/payroll-overtime-rates') && method === 'GET') {
          return json({
            companyId: COMPANY_ID,
            weekdayRate: 150,
            weeklyOffRate: 200,
            holidayRate: 300,
            version: 0,
          });
        }
        return undefined;
      },
      (path, _u, method, bodyText) => {
        if (path.endsWith('/payroll-tax-tables') && method === 'POST') {
          createdBody = JSON.parse(bodyText || '{}') as Record<string, unknown>;
          return json(TABLES[1], 201);
        }
        if (path.endsWith('/payroll-overtime-rates') && method === 'PUT') {
          savedOtBody = JSON.parse(bodyText || '{}') as Record<string, unknown>;
          return json({
            companyId: COMPANY_ID,
            weekdayRate: 160,
            weeklyOffRate: 200,
            holidayRate: 300,
            version: 1,
          });
        }
        return undefined;
      },
    ]);

    renderTaxPage();

    await user.click(await screen.findByRole('tab', { name: /Giảm trừ gia cảnh/i }));
    await user.click(screen.getByRole('button', { name: /Thêm mốc hiệu lực/i }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: /Lưu/i }));
    await waitFor(() => {
      expect(createdBody).not.toBeNull();
    });

    await user.click(screen.getByRole('tab', { name: /Hệ số làm thêm giờ/i }));
    const saveOtBtn = await screen.findByRole('button', { name: /Lưu hệ số làm thêm giờ/i });
    await user.click(saveOtBtn);
    await waitFor(() => {
      expect(savedOtBody).not.toBeNull();
    });
  });

  it('blocks tax-tables page without PAYROLL:VIEW and fires zero payroll requests', async () => {
    const calledPayroll: string[] = [];
    mockFetch(
      [
        (path) => {
          if (path.includes('payroll')) calledPayroll.push(path);
          return undefined;
        },
      ],
      [],
    );

    renderTaxPage();

    expect(
      await screen.findByText('Bạn không có quyền thao tác chức năng tiền lương'),
    ).toBeInTheDocument();
    expect(calledPayroll).toEqual([]);
  });

  it('remounts OvertimeRatesTab form when companyId changes even with identical version', async () => {
    mockFetch([
      (path) => {
        if (path.includes('/c1/payroll-overtime-rates')) {
          return json({
            companyId: 'c1',
            weekdayRate: 150,
            weeklyOffRate: 200,
            holidayRate: 300,
            version: 0,
          });
        }
        if (path.includes('/c2/payroll-overtime-rates')) {
          return json({
            companyId: 'c2',
            weekdayRate: 180,
            weeklyOffRate: 220,
            holidayRate: 350,
            version: 0,
          });
        }
        return undefined;
      },
    ]);

    const client = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    });
    const view = render(
      <AppProviders queryClient={client}>
        <OvertimeRatesTab companyId="c1" canUpdate />
      </AppProviders>,
    );

    expect(await screen.findByDisplayValue('150')).toBeInTheDocument();

    view.rerender(
      <AppProviders queryClient={client}>
        <OvertimeRatesTab companyId="c2" canUpdate />
      </AppProviders>,
    );

    expect(await screen.findByDisplayValue('180')).toBeInTheDocument();
  });
});
