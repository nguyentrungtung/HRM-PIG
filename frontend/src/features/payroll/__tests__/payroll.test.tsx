import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { FormulaDryRunPage } from '../pages/FormulaDryRunPage';
import { FormulaSetsPage } from '../pages/FormulaSetsPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const EMP_ID = '00000000-0000-0000-0001-000000000001';

type Handler = (path: string, url: URL, method: string, bodyText: string) => Response | undefined;

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function problemResponse(
  status: number,
  code: string,
  extra: Record<string, unknown> = {},
): Response {
  return new Response(JSON.stringify({ status, code, ...extra }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  });
}

function meResponse(permissions: string[]): Response {
  return jsonResponse({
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

async function parseFetchCall(
  input: RequestInfo | URL,
  init?: RequestInit,
): Promise<{ path: string; url: URL; method: string; bodyText: string }> {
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

function installFetchMock(handlers: readonly Handler[]): void {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const { path, url, method, bodyText } = await parseFetchCall(input, init);
    if (path === '/auth/csrf') return new Response(null, { status: 204 });
    if (path === '/companies') {
      return jsonResponse([
        {
          id: COMPANY_ID,
          code: 'PIG',
          name: 'Công ty PIG',
          employeeCodePrefix: 'PIG',
          weeklyDaysOff: [6, 7],
          approvalReminderHours: 24,
          version: 0,
        },
      ]);
    }
    for (const h of handlers) {
      const res = h(path, url, method, bodyText);
      if (res) return res;
    }
    return jsonResponse({ detail: `Unhandled ${method} ${path}` }, 404);
  });
}

function renderWithApp(initialPath: string, children: ReactNode): QueryClient {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <AppProviders queryClient={client}>
      <MemoryRouter initialEntries={[initialPath]}>{children}</MemoryRouter>
    </AppProviders>,
  );
  return client;
}

const VARS = [
  {
    code: 'luong_co_ban',
    label: 'Lương cơ bản',
    group: 'SALARY',
    valueKind: 'MONEY',
    description: 'Lương CB',
  },
  {
    code: 'cong_chuan',
    label: 'Công chuẩn',
    group: 'ATTENDANCE',
    valueKind: 'NUMBER',
    description: 'Công chuẩn',
  },
  {
    code: 'cong_thuc_te',
    label: 'Công thực tế',
    group: 'ATTENDANCE',
    valueKind: 'NUMBER',
    description: 'Công thực tế',
  },
];

describe('payroll formula & dry-run UI', () => {
  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=test-csrf';
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('shows empty state, inserts variables in FormulaEditor, and saves new version (AC1)', async () => {
    const user = userEvent.setup();
    let activeSet: Record<string, unknown> | null = null;
    const savedBodies: unknown[] = [];

    installFetchMock([
      (path) => (path === '/auth/me' ? meResponse(['PAYROLL:VIEW', 'PAYROLL:UPDATE']) : undefined),
      (path) => (path.endsWith('/payroll-variables') ? jsonResponse(VARS) : undefined),
      (path) => {
        if (path.endsWith('/payroll-formula-sets/active')) {
          return activeSet
            ? jsonResponse(activeSet)
            : problemResponse(404, 'PAYROLL_FORMULA_SET_NOT_FOUND');
        }
        return undefined;
      },
      (path, _u, method, bodyText) => {
        if (path.endsWith('/payroll-formula-sets') && method === 'POST') {
          const parsed = JSON.parse(bodyText || '{}') as Record<string, unknown>;
          savedBodies.push(parsed);
          activeSet = {
            id: 'fs-1',
            companyId: COMPANY_ID,
            versionNumber: 1,
            active: true,
            note: null,
            createdByName: 'HR',
            createdAt: '2026-12-16T09:00:00Z',
            items: (parsed.items as Record<string, unknown>[]).map((it) => ({
              ...it,
              ast: { type: 'var', name: 'luong_co_ban', start: 0, end: 12 },
            })),
          };
          return jsonResponse(activeSet, 201);
        }
        return undefined;
      },
    ]);

    renderWithApp(
      paths.payrollFormulas,
      <Routes>
        <Route path={paths.payrollFormulas} element={<FormulaSetsPage />} />
      </Routes>,
    );

    expect(await screen.findByText('Công ty chưa có bảng công thức lương nào')).toBeInTheDocument();

    const [firstAddBtn] = screen.getAllByRole('button', { name: /Thêm khoản lương/i });
    if (!firstAddBtn) throw new Error('Missing add button');
    await user.click(firstAddBtn);
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Mã khoản/i), 'luong_theo_cong');
    await user.type(within(dialog).getByLabelText(/Tên khoản lương/i), 'Lương theo công');
    await user.click(within(dialog).getByText('luong_co_ban'));
    await user.type(within(dialog).getByLabelText(/Công thức/i), ' / cong_chuan * cong_thuc_te');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    await user.click(screen.getByRole('button', { name: /Lưu phiên bản mới/i }));
    await waitFor(() => {
      expect(savedBodies).toHaveLength(1);
    });
    expect(await screen.findByText(/Phiên bản 1 \(đang dùng\)/)).toBeInTheDocument();
  });

  it('highlights unknown variable at backend offset (AC3) and shows cycle error (AC2)', async () => {
    const user = userEvent.setup();
    let attempt = 0;

    installFetchMock([
      (path) => (path === '/auth/me' ? meResponse(['PAYROLL:VIEW', 'PAYROLL:UPDATE']) : undefined),
      (path) => (path.endsWith('/payroll-variables') ? jsonResponse(VARS) : undefined),
      (path) =>
        path.endsWith('/payroll-formula-sets/active')
          ? jsonResponse({
              id: 'fs-1',
              companyId: COMPANY_ID,
              versionNumber: 1,
              active: true,
              note: null,
              createdByName: 'HR',
              createdAt: '2026-12-16T09:00:00Z',
              items: [
                {
                  code: 'k1',
                  name: 'Khoản 1',
                  kind: 'TAXABLE_INCOME',
                  displayOrder: 1,
                  expression: 'luong_co_ban + thuong_tet',
                  ast: { type: 'number', value: 1, start: 0, end: 1 },
                },
              ],
            })
          : undefined,
      (path, _u, method) => {
        if (path.endsWith('/payroll-formula-sets') && method === 'POST') {
          attempt++;
          if (attempt === 1) {
            return problemResponse(422, 'PAYROLL_FORMULA_UNKNOWN_VARIABLE', {
              itemCode: 'k1',
              variable: 'thuong_tet',
              startOffset: 15,
              endOffset: 25,
            });
          }
          return problemResponse(422, 'PAYROLL_FORMULA_CYCLE', { cycle: ['a', 'b', 'a'] });
        }
        return undefined;
      },
    ]);

    renderWithApp(
      paths.payrollFormulas,
      <Routes>
        <Route path={paths.payrollFormulas} element={<FormulaSetsPage />} />
      </Routes>,
    );

    await screen.findByText('Khoản 1');
    // Edit item to trigger dirty state and save
    await user.click(screen.getByRole('button', { name: 'Sửa khoản lương' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    await user.click(screen.getByRole('button', { name: /Lưu phiên bản mới/i }));
    const highlighted = await screen.findByText('thuong_tet');
    expect(highlighted.tagName.toLowerCase()).toBe('mark');

    await user.click(screen.getByRole('button', { name: /Lưu phiên bản mới/i }));
    expect(await screen.findByText(/a → b → a/)).toBeInTheDocument();
  });

  it('evaluates dry-run for an employee and displays 8.695.652 đ with inputs (AC4, AC5)', async () => {
    const user = userEvent.setup();
    let postedDryRun: unknown = null;

    installFetchMock([
      (path) => (path === '/auth/me' ? meResponse(['PAYROLL:VIEW']) : undefined),
      (path) => (path.endsWith('/payroll-variables') ? jsonResponse(VARS) : undefined),
      (path) =>
        path.endsWith('/payroll-employees')
          ? jsonResponse([{ id: EMP_ID, code: 'PIG00001', fullName: 'Nguyễn Văn X' }])
          : undefined,
      (path, _u, method, bodyText) => {
        if (path.endsWith('/payroll-formula-sets/dry-run') && method === 'POST') {
          postedDryRun = JSON.parse(bodyText || '{}');
          return jsonResponse({
            employeeId: EMP_ID,
            employeeCode: 'PIG00001',
            employeeName: 'Nguyễn Văn X',
            month: '2026-06',
            timesheetStatus: 'NONE',
            resolvedVariables: [],
            items: [
              {
                code: 'luong_theo_cong',
                name: 'Lương theo công',
                kind: 'TAXABLE_INCOME',
                displayOrder: 1,
                expression: 'luong_co_ban / cong_chuan * cong_thuc_te',
                inputsUsed: { luong_co_ban: 10000000, cong_chuan: 23, cong_thuc_te: 20 },
                amount: 8695652,
              },
            ],
          });
        }
        return undefined;
      },
    ]);

    renderWithApp(
      paths.payrollDryRun,
      <Routes>
        <Route path={paths.payrollDryRun} element={<FormulaDryRunPage />} />
      </Routes>,
    );

    const empCombo = await screen.findByRole('combobox');
    await user.click(empCombo);
    const option = await screen.findByText('Nguyễn Văn X (PIG00001)');
    await user.click(option);

    await user.click(screen.getByRole('button', { name: /Chạy thử/i }));
    await waitFor(() => {
      expect(postedDryRun).not.toBeNull();
    });
    expect(await screen.findByText('8.695.652 đ')).toBeInTheDocument();
    expect(screen.getByText(/luong_co_ban = 10\.000\.000/)).toBeInTheDocument();
    expect(screen.getByText(/không tạo kỳ lương hay phiếu lương nào/i)).toBeInTheDocument();
  });

  it('denies formula & dry-run pages without PAYROLL:VIEW and fires zero payroll requests', async () => {
    const calledPayroll: string[] = [];
    installFetchMock([
      (path) => (path === '/auth/me' ? meResponse([]) : undefined),
      (path) => {
        if (path.includes('payroll')) calledPayroll.push(path);
        return undefined;
      },
    ]);

    renderWithApp(
      paths.payrollFormulas,
      <Routes>
        <Route path={paths.payrollFormulas} element={<FormulaSetsPage />} />
      </Routes>,
    );
    expect(
      await screen.findByText('Bạn không có quyền thao tác chức năng tiền lương'),
    ).toBeInTheDocument();

    renderWithApp(
      paths.payrollDryRun,
      <Routes>
        <Route path={paths.payrollDryRun} element={<FormulaDryRunPage />} />
      </Routes>,
    );
    await waitFor(() => {
      expect(screen.getAllByText('Bạn không có quyền thao tác chức năng tiền lương')).toHaveLength(
        2,
      );
    });
    expect(calledPayroll).toEqual([]);
  });

  it('clears FormulaItemModal inputs when reopening Add after Edit and keeps draft base version', async () => {
    const user = userEvent.setup();
    let activeVersion = 1;
    let savedExpectedVersion: unknown = 'unset';

    installFetchMock([
      (path) => (path === '/auth/me' ? meResponse(['PAYROLL:VIEW', 'PAYROLL:UPDATE']) : undefined),
      (path) => (path.endsWith('/payroll-variables') ? jsonResponse(VARS) : undefined),
      (path) =>
        path.endsWith('/payroll-formula-sets/active')
          ? jsonResponse({
              id: `fs-${String(activeVersion)}`,
              companyId: COMPANY_ID,
              versionNumber: activeVersion,
              active: true,
              note: null,
              createdByName: 'HR',
              createdAt: '2026-12-16T09:00:00Z',
              items: [
                {
                  code: 'k1',
                  name: 'Khoản 1',
                  kind: 'TAXABLE_INCOME',
                  displayOrder: 1,
                  expression: 'luong_co_ban',
                  ast: { type: 'var', name: 'luong_co_ban', start: 0, end: 12 },
                },
              ],
            })
          : undefined,
      (path, _u, method, bodyText) => {
        if (path.endsWith('/payroll-formula-sets') && method === 'POST') {
          const parsed = JSON.parse(bodyText || '{}') as { expectedVersionNumber?: number | null };
          savedExpectedVersion = parsed.expectedVersionNumber;
          return problemResponse(409, 'PAYROLL_CONFLICT');
        }
        return undefined;
      },
    ]);

    const client = renderWithApp(
      paths.payrollFormulas,
      <Routes>
        <Route path={paths.payrollFormulas} element={<FormulaSetsPage />} />
      </Routes>,
    );

    await screen.findByText('Khoản 1');
    await user.click(screen.getByRole('button', { name: 'Sửa khoản lương' }));
    const editDialog = await screen.findByRole('dialog');
    await user.click(within(editDialog).getByRole('button', { name: 'Lưu' }));

    await user.click(screen.getByRole('button', { name: /Thêm khoản lương/i }));
    const addDialog = await screen.findByRole('dialog');
    const codeInput = within(addDialog).getByLabelText(/Mã khoản/i);
    expect(codeInput).toHaveValue('');
    expect(codeInput).not.toBeDisabled();
    await user.click(within(addDialog).getByRole('button', { name: 'Huỷ' }));

    activeVersion = 2;
    await client.invalidateQueries({ queryKey: ['payroll', 'acc-1', 'formula', 'active'] });
    await waitFor(() => {
      expect(screen.getByText(/Phiên bản 2/i)).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Lưu phiên bản mới/i }));
    await waitFor(() => {
      expect(savedExpectedVersion).toBe(1);
    });
  });
});
