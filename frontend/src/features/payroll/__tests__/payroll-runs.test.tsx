import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { PayrollRunDetailPage } from '../pages/PayrollRunDetailPage';
import { PayrollRunsPage } from '../pages/PayrollRunsPage';

const CO = '00000000-0000-0000-0000-000000000010';
const RUN_ID = '00000000-0000-0000-0000-000000000099';
const SLIP_ID = '00000000-0000-0000-0000-000000000077';
const HR_PERMS = [
  'PAYROLL:VIEW',
  'PAYROLL:CREATE',
  'PAYROLL:UPDATE',
  'PAYROLL:APPROVE',
  'SENSITIVE:VIEW',
];

type Handler = (path: string, method: string, body: string) => Response | undefined;
const json = (b: unknown, s = 200) =>
  new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': 'application/json' } });
const prob = (s: number, code: string) =>
  new Response(JSON.stringify({ status: s, code }), {
    status: s,
    headers: { 'Content-Type': 'application/problem+json' },
  });

const makeRun = (status: 'DRAFT' | 'CLOSED') => ({
  id: RUN_ID,
  companyId: CO,
  month: '2027-03',
  status,
  calcStatus: 'READY',
  calcGeneration: 1,
  totalEmployees: 1,
  processedEmployees: 1,
  timesheetVersion: 2,
  formulaVersion: 1,
  totalGross: 20_000_000,
  totalInsurance: 2_100_000,
  totalPit: 500_000,
  totalNet: 17_400_000,
  workflowRequestId: null,
  approvedAt: status === 'CLOSED' ? '2027-03-30T00:00:00Z' : null,
  closedAt: status === 'CLOSED' ? '2027-03-31T00:00:00Z' : null,
  reopenCount: 0,
  lastReopenReason: null,
  lastRejectionReason: null,
  calcError: null,
  version: 3,
  createdAt: '2027-03-28T00:00:00Z',
  updatedAt: '2027-03-28T00:00:00Z',
  approvalSteps: [],
});

const makeSlip = (bonusAmount = 0) => ({
  id: SLIP_ID,
  employeeId: 'e-1',
  employeeCode: 'PIG001',
  employeeName: 'Nguyễn Văn An',
  unitName: 'Kỹ thuật',
  standardUnits: 22,
  paidUnits: 22,
  bonusAmount,
  otherDeductionAmount: 0,
  adjustmentNote: null,
  grossAmount: 20_000_000 + bonusAmount,
  insuranceAmount: 2_100_000,
  taxableIncomeAmount: 6_900_000 + bonusAmount,
  pitAmount: 500_000,
  netAmount: 17_400_000 + bonusAmount,
  missingSalaryProfile: false,
  version: 1,
});

async function parseReq(input: RequestInfo | URL, init?: RequestInit) {
  const raw = typeof input === 'string' ? input : input instanceof Request ? input.url : '';
  const path = new URL(raw, 'http://localhost').pathname.replace(/^\/api\/v1/, '');
  const method = (input instanceof Request ? input.method : (init?.method ?? 'GET')).toUpperCase();
  const body =
    input instanceof Request
      ? await input.clone().text()
      : typeof init?.body === 'string'
        ? init.body
        : '';
  return { path, method, body };
}

function mockApi(handlers: readonly Handler[], perms: string[] = HR_PERMS): void {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const { path, method, body } = await parseReq(input, init);
    if (path === '/auth/csrf') return new Response(null, { status: 204 });
    if (path === '/auth/me') {
      return json({
        id: 'acc-1',
        email: 'hr@hrm.local',
        systemAdmin: false,
        companies: [
          {
            companyId: CO,
            roleId: 'r',
            roleName: 'HR',
            scope: 'COMPANY',
            unitId: null,
            viewSensitive: perms.includes('SENSITIVE:VIEW'),
            permissions: perms,
          },
        ],
        scope: {
          wholeGroup: false,
          companies: { [CO]: { wholeCompany: true, unitIds: [], self: false } },
        },
      });
    }
    if (path === '/companies')
      return json([
        {
          id: CO,
          code: 'PIG',
          name: 'PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]);
    for (const h of handlers) {
      const r = h(path, method, body);
      if (r) return r;
    }
    return json({ detail: `Unhandled ${method} ${path}` }, 404);
  });
}

function renderRoute(initial: string): void {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <AppProviders queryClient={qc}>
      <MemoryRouter initialEntries={[initial]}>
        <Routes>
          <Route path={paths.payrollRuns} element={<PayrollRunsPage />} />
          <Route path={`${paths.payrollRuns}/:id`} element={<PayrollRunDetailPage />} />
        </Routes>
      </MemoryRouter>
    </AppProviders>,
  );
}

describe('PayrollRunsPage & PayrollRunDetailPage (AC1-AC7)', () => {
  beforeEach(() => vi.restoreAllMocks());
  afterEach(() => vi.restoreAllMocks());

  it('shows error + retry, empty CTA, inline 422 on unclosed timesheet, and blocks missing perms', async () => {
    const user = userEvent.setup();
    let listCalls = 0;
    mockApi([
      (p, m) =>
        p.endsWith('/payroll-runs') && m === 'GET'
          ? ++listCalls === 1
            ? prob(500, 'COMMON_INTERNAL')
            : json([])
          : undefined,
      (p, m) =>
        p.endsWith('/payroll-runs') && m === 'POST'
          ? prob(422, 'PAYROLL_TIMESHEET_NOT_CLOSED')
          : undefined,
    ]);
    renderRoute(paths.payrollRuns);
    await user.click(await screen.findByRole('button', { name: /Thử lại/i }));
    expect(await screen.findByText(/Chưa có kỳ lương nào/i)).toBeInTheDocument();
    const [createBtn] = screen.getAllByRole('button', { name: /Lập kỳ lương/i });
    if (!createBtn) throw new Error('create button missing');
    await user.click(createBtn);
    const dlg = await screen.findByRole('dialog');
    await user.click(within(dlg).getByRole('button', { name: /Lập kỳ lương/i }));
    expect(await within(dlg).findByText(/Bảng công tháng này chưa chốt/i)).toBeInTheDocument();

    const hits: string[] = [];
    vi.restoreAllMocks();
    mockApi(
      [
        (p) => {
          if (p.includes('payroll')) hits.push(p);
          return undefined;
        },
      ],
      ['PAYROLL:VIEW'],
    );
    renderRoute(paths.payrollRuns);
    expect(
      await screen.findByText(/không có quyền thao tác chức năng tiền lương/i),
    ).toBeInTheDocument();
    expect(hits).toEqual([]);
  });

  it('edits DRAFT bonus inline, preserves form on 422, hides bank export before CLOSED', async () => {
    const user = userEvent.setup();
    let slip = makeSlip(0);
    let patchCalls = 0;
    mockApi([
      (p, m) =>
        p.endsWith(`/payroll-runs/${RUN_ID}`) && m === 'GET' ? json(makeRun('DRAFT')) : undefined,
      (p, m) =>
        p.endsWith('/payslips') && m === 'GET'
          ? json({ content: [slip], page: 0, size: 20, totalElements: 1, totalPages: 1 })
          : undefined,
      (p, m) => (p.endsWith('/payroll-bank-templates') && m === 'GET' ? json([]) : undefined),
      (p, m, b) => {
        if (!p.includes(`/payslips/${SLIP_ID}`) || m !== 'PATCH') return undefined;
        if (++patchCalls === 1) return prob(422, 'PAYROLL_RUN_INVALID_STATE');
        const parsed = JSON.parse(b) as { bonusAmount: number };
        slip = makeSlip(parsed.bonusAmount);
        return json(slip);
      },
    ]);
    renderRoute(paths.payrollRun(RUN_ID));
    expect(await screen.findByText(/PIG001 — Nguyễn Văn An/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Xuất file chi lương/i })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Sửa thưởng/i }));
    const dlg = await screen.findByRole('dialog');
    const bonusInput = within(dlg).getByLabelText(/Thưởng \(VND\)/i);
    await user.clear(bonusInput);
    await user.type(bonusInput, '1000000');
    await user.click(within(dlg).getByRole('button', { name: /Lưu/i }));
    expect(
      await within(dlg).findByText(/Trạng thái kỳ lương hiện tại không cho phép/i),
    ).toBeInTheDocument();
    expect(bonusInput).toHaveValue('1.000.000');
    await user.click(within(dlg).getByRole('button', { name: /Lưu/i }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(await screen.findByText(/18\.400\.000 đ/)).toBeInTheDocument();
  });

  it('shows bank export & mandatory-reason reopen on CLOSED runs and downloads bank Excel', async () => {
    const user = userEvent.setup();
    let exportedPath = '';
    let reopenBody = '';
    mockApi([
      (p, m) =>
        p.endsWith(`/payroll-runs/${RUN_ID}`) && m === 'GET' ? json(makeRun('CLOSED')) : undefined,
      (p, m) =>
        p.endsWith('/payslips') && m === 'GET'
          ? json({ content: [makeSlip(0)], page: 0, size: 20, totalElements: 1, totalPages: 1 })
          : undefined,
      (p, m) =>
        p.endsWith('/payroll-bank-templates') && m === 'GET'
          ? json([
              {
                id: 'tpl-1',
                companyId: CO,
                name: 'VCB',
                bankCode: 'VCB',
                isDefault: true,
                transferNotePattern: 'Luong {month}',
                columns: [{ fieldKey: 'STT', header: 'STT' }],
                version: 0,
              },
            ])
          : undefined,
      (p, m) => {
        if (!p.endsWith('/bank-export') || m !== 'GET') return undefined;
        exportedPath = p;
        return new Response('xlsx', { status: 200 });
      },
      (p, m, b) => {
        if (!p.endsWith('/reopen') || m !== 'POST') return undefined;
        reopenBody = b;
        return json(makeRun('DRAFT'));
      },
    ]);
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    renderRoute(paths.payrollRun(RUN_ID));
    await user.click(await screen.findByRole('button', { name: /Xuất file chi lương/i }));
    const bankDlg = await screen.findByRole('dialog');
    await user.click(within(bankDlg).getByRole('button', { name: /Tải file chi lương/i }));
    await waitFor(() => {
      expect(exportedPath).toContain('/bank-export');
    });
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Mở lại kỳ lương/i }));
    const reopenDlg = await screen.findByRole('dialog');
    await user.click(within(reopenDlg).getByRole('button', { name: /Mở lại kỳ lương/i }));
    expect(await within(reopenDlg).findByText(/Vui lòng nhập lý do mở lại/i)).toBeInTheDocument();
    await user.type(within(reopenDlg).getByLabelText(/Lý do mở lại/i), '  Bổ sung thưởng  ');
    await user.click(within(reopenDlg).getByRole('button', { name: /Mở lại kỳ lương/i }));
    await waitFor(() => {
      expect(reopenBody).toContain('Bổ sung thưởng');
    });
  });
});
