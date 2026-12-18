import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { MyPayslipsPage } from '../pages/MyPayslipsPage';

const CO = '00000000-0000-0000-0000-000000000010';
type Handler = (path: string, method: string) => Response | undefined;
const json = (b: unknown, s = 200) =>
  new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': 'application/json' } });

const LIST = [
  {
    id: 'slip-03',
    month: '2027-03',
    closedAt: '2027-03-31T00:00:00Z',
    grossAmount: 22_000_000,
    pitAmount: 750_000,
    netAmount: 19_000_000,
  },
  {
    id: 'slip-02',
    month: '2027-02',
    closedAt: '2027-02-28T00:00:00Z',
    grossAmount: 20_000_000,
    pitAmount: 500_000,
    netAmount: 17_400_000,
  },
];

const detail = (id: string, month: string, netAmount: number) => ({
  id,
  runId: `run-${month}`,
  month,
  employeeId: 'e-1',
  employeeCode: 'PIG001',
  employeeName: 'Nguyễn Văn Đạt',
  unitName: 'Kỹ thuật',
  standardUnits: 22,
  paidUnits: 22,
  bonusAmount: 0,
  otherDeductionAmount: 0,
  adjustmentNote: null,
  grossAmount: netAmount + 3_000_000,
  insuranceAmount: 2_100_000,
  taxableIncomeAmount: 7_000_000,
  pitAmount: 500_000,
  netAmount,
  bankName: 'Vietcombank',
  bankBranch: 'Hà Nội',
  missingSalaryProfile: false,
  version: 1,
  items: [
    {
      code: 'luong_co_ban',
      name: 'Lương cơ bản',
      kind: 'TAXABLE_INCOME',
      displayOrder: 1,
      amount: netAmount + 3_000_000,
    },
    { code: 'thue_tncn', name: 'Thuế TNCN', kind: 'DEDUCTION', displayOrder: 2, amount: 500_000 },
  ],
});

const EMP_ME = {
  id: 'emp-acc',
  email: 'nv@hrm.local',
  systemAdmin: false,
  companies: [
    {
      companyId: CO,
      roleId: 'r-emp',
      roleName: 'Nhân viên',
      scope: 'SELF',
      unitId: null,
      viewSensitive: false,
      permissions: [],
    },
  ],
  scope: {
    wholeGroup: false,
    companies: { [CO]: { wholeCompany: false, unitIds: [], self: true } },
  },
};

function mockEmployeeApi(handlers: readonly Handler[]): void {
  vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
    const raw = input instanceof Request ? input.url : String(input);
    const path = new URL(raw, 'http://localhost').pathname.replace(/^\/api\/v1/, '');
    const method = (
      input instanceof Request ? input.method : (init?.method ?? 'GET')
    ).toUpperCase();
    if (path === '/auth/csrf') return Promise.resolve(new Response(null, { status: 204 }));
    if (path === '/auth/me') return Promise.resolve(json(EMP_ME));
    if (path === '/companies') return Promise.resolve(json([]));
    for (const h of handlers) {
      const r = h(path, method);
      if (r) return Promise.resolve(r);
    }
    return Promise.resolve(json({ detail: `Unhandled ${method} ${path}` }, 404));
  });
}

function renderMine(url: string = paths.myPayslips): void {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <AppProviders queryClient={qc}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path={paths.myPayslips} element={<MyPayslipsPage />} />
        </Routes>
      </MemoryRouter>
    </AppProviders>,
  );
}

describe('MyPayslipsPage (AC8-AC9)', () => {
  beforeEach(() => vi.restoreAllMocks());
  afterEach(() => vi.restoreAllMocks());

  it('shows error retry then empty state when no closed payslips exist', async () => {
    const user = userEvent.setup();
    let calls = 0;
    mockEmployeeApi([
      (p, m) =>
        p === '/my-payslips' && m === 'GET'
          ? ++calls === 1
            ? json({ status: 500 }, 500)
            : json([])
          : undefined,
    ]);
    renderMine();
    await user.click(await screen.findByRole('button', { name: /Thử lại/i }));
    expect(await screen.findByText(/Chưa có phiếu lương nào được phát hành/i)).toBeInTheDocument();
  });

  it('honors ?month query param, displays itemized breakdown, switches months, and downloads PDF', async () => {
    const user = userEvent.setup();
    let pdfPath = '';
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    mockEmployeeApi([
      (p, m) => (p === '/my-payslips' && m === 'GET' ? json(LIST) : undefined),
      (p, m) =>
        p === '/my-payslips/slip-02' && m === 'GET'
          ? json(detail('slip-02', '2027-02', 17_400_000))
          : undefined,
      (p, m) =>
        p === '/my-payslips/slip-03' && m === 'GET'
          ? json(detail('slip-03', '2027-03', 19_000_000))
          : undefined,
      (p, m) => {
        if (p === '/my-payslips/slip-03/pdf' && m === 'GET') {
          pdfPath = p;
          return new Response('%PDF-1.4', {
            status: 200,
            headers: { 'Content-Type': 'application/pdf' },
          });
        }
        return undefined;
      },
    ]);
    renderMine(`${paths.myPayslips}?month=2027-02`);
    expect(await screen.findByText(/17\.400\.000 đ/)).toBeInTheDocument();
    expect(screen.getByText('Lương cơ bản')).toBeInTheDocument();
    await user.click(screen.getByRole('combobox', { name: /Chọn kỳ lương/i }));
    await user.click(await screen.findByText('2027-03'));
    expect(await screen.findByText(/19\.000\.000 đ/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Tải PDF phiếu lương/i }));
    await waitFor(() => {
      expect(pdfPath).toBe('/my-payslips/slip-03/pdf');
    });
  });
});
