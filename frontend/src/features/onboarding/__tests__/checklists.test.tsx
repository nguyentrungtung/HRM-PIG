import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import type { CurrentAccount } from '../../identity';
import { EmployeeChecklistsTab } from '../components/EmployeeChecklistsTab';
import { ChecklistDetailPage, ChecklistsPage } from '../pages/ChecklistsPage';

const api = `${window.location.origin}/api/v1`;
const CO = '0190f0d6-0000-7000-8000-0000000000c1';
const EMP = '0190f0d6-0000-7000-8000-0000000000e1';
const CL_ON = '0190f0d6-0000-7000-8000-000000000011';
const CL_OFF = '0190f0d6-0000-7000-8000-000000000012';
const IT_ON = '0190f0d6-0000-7000-8000-000000000021';
const IT_AST = '0190f0d6-0000-7000-8000-000000000022';

const me: CurrentAccount = {
  id: '0190f0d6-0000-7000-8000-000000000001',
  email: 'hr@example.com',
  systemAdmin: false,
  companies: [
    {
      companyId: CO,
      permissions: ['ONBOARDING:VIEW', 'ONBOARDING:CREATE', 'ONBOARDING:UPDATE'],
    },
  ],
  scope: { wholeGroup: false, companies: {} },
};

const onbChecklist = {
  id: CL_ON,
  companyId: CO,
  employeeId: EMP,
  employeeCode: 'PIG001',
  employeeName: 'Nguyễn Văn A',
  templateId: null,
  kind: 'ONBOARDING',
  referenceDate: '2026-04-01',
  status: 'OPEN',
  totalItems: 1,
  resolvedItems: 0,
  canManage: true,
  canClose: true,
  closedAt: null,
  closedByEmail: null,
  items: [
    {
      id: IT_ON,
      position: 0,
      sourceKind: 'TEMPLATE',
      title: 'Cấp laptop',
      description: null,
      assigneeKind: 'ROLE',
      assigneeRoleId: null,
      assigneeEmployeeId: null,
      assigneeName: 'IT',
      assetId: null,
      assetCode: null,
      dueDate: '2026-04-01',
      status: 'PENDING',
      completedAt: null,
      completedByEmail: null,
      note: null,
      skipReason: null,
      canComplete: true,
      canSkip: true,
    },
  ],
};

const offChecklist = (itemStatus: string, skipReason: string | null = null) => ({
  ...onbChecklist,
  id: CL_OFF,
  kind: 'OFFBOARDING',
  status: itemStatus === 'PENDING' ? 'OPEN' : 'CLOSED',
  referenceDate: '2026-04-30',
  resolvedItems: itemStatus === 'PENDING' ? 0 : 1,
  items: [
    {
      ...onbChecklist.items[0],
      id: IT_AST,
      title: 'Thu hồi LT-001',
      sourceKind: 'ASSET',
      assetId: '0190f0d6-0000-7000-8000-000000000099',
      assetCode: 'LT-001',
      assigneeName: 'HR',
      dueDate: '2026-04-30',
      status: itemStatus,
      skipReason,
      canComplete: itemStatus === 'PENDING',
      canSkip: itemStatus === 'PENDING',
    },
  ],
});

const server = setupServer(
  http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
  http.get(`${api}/auth/me`, () => HttpResponse.json(me)),
  http.get(`${api}/companies`, () =>
    HttpResponse.json([{ id: CO, code: 'PIG', name: 'Công ty PIG' }]),
  ),
  http.get(`${api}/employees/${EMP}/checklists`, () => HttpResponse.json([onbChecklist])),
);

beforeAll(() => {
  server.listen();
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

const wrap = (ui: React.ReactNode, route = '/') => {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <AppProviders queryClient={qc}>
      <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
    </AppProviders>,
  );
};

describe('Checklists UI (AC1, AC3, AC4, AC5)', () => {
  it('shows employee onboarding item due on hire date and completes it (AC1)', async () => {
    const user = userEvent.setup();
    let completed = false;
    server.use(
      http.post(`${api}/checklists/${CL_ON}/items/${IT_ON}/complete`, () => {
        completed = true;
        return HttpResponse.json({ ...onbChecklist, resolvedItems: 1 });
      }),
    );

    wrap(<EmployeeChecklistsTab employeeId={EMP} />);
    expect(await screen.findByText('Cấp laptop')).toBeInTheDocument();
    expect(screen.getAllByText('2026-04-01').length).toBeGreaterThan(0);

    await user.click(screen.getByRole('button', { name: 'Hoàn thành' }));
    await waitFor(() => {
      expect(completed).toBe(true);
    });
  });

  it('blocks close when pending (AC3/AC4) and persists skip reason (AC5)', async () => {
    const user = userEvent.setup();
    let current = offChecklist('PENDING');
    server.use(
      http.get(`${api}/companies/${CO}/onboarding-items/mine`, () => HttpResponse.json([])),
      http.get(`${api}/companies/${CO}/checklists`, () =>
        HttpResponse.json({
          content: [current],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        }),
      ),
      http.get(`${api}/checklists/${CL_OFF}`, () => HttpResponse.json(current)),
      http.post(`${api}/checklists/${CL_OFF}/close`, () =>
        HttpResponse.json(
          { code: 'ONBOARDING_INCOMPLETE_ITEMS', pendingTitles: ['Thu hồi LT-001'] },
          { status: 422 },
        ),
      ),
      http.post(`${api}/checklists/${CL_OFF}/items/${IT_AST}/skip`, async ({ request }) => {
        const body = (await request.json()) as { reason: string };
        current = offChecklist('SKIPPED', body.reason);
        return HttpResponse.json(current);
      }),
    );

    wrap(
      <Routes>
        <Route path="/checklists" element={<ChecklistsPage />} />
        <Route path="/checklists/:id" element={<ChecklistDetailPage />} />
      </Routes>,
      `/checklists/${CL_OFF}`,
    );

    expect(await screen.findByText('Thu hồi LT-001')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Đóng hồ sơ nghỉ việc' }));
    expect(await screen.findByText(/Còn việc chưa hoàn thành.*Thu hồi LT-001/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Bỏ qua' }));
    await user.type(await screen.findByLabelText('Lý do bỏ qua'), 'Mất, đã bồi thường');
    await user.click(screen.getByRole('button', { name: 'Lưu' }));

    await waitFor(() => {
      expect(current.items[0]?.skipReason).toBe('Mất, đã bồi thường');
    });
    expect(await screen.findByText('Mất, đã bồi thường')).toBeInTheDocument();
  });

  it('lists assigned items on ChecklistsPage and opens ReturnAssetModal for asset items', async () => {
    const user = userEvent.setup();
    let returnedCondition: string | undefined;
    const pendingOff = offChecklist('PENDING');
    server.use(
      http.get(`${api}/companies/${CO}/onboarding-items/mine`, () =>
        HttpResponse.json([
          {
            id: IT_AST,
            checklistId: CL_OFF,
            checklistKind: 'OFFBOARDING',
            employeeId: EMP,
            employeeCode: 'PIG001',
            employeeName: 'Nguyễn Văn A',
            sourceKind: 'ASSET_RETURN',
            title: 'Thu hồi LT-001',
            assetId: '0190f0d6-0000-7000-8000-000000000099',
            assetCode: 'LT-001',
            dueDate: '2026-04-30',
            assigneeName: 'HR',
          },
        ]),
      ),
      http.get(`${api}/companies/${CO}/checklists`, () =>
        HttpResponse.json({
          content: [pendingOff],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        }),
      ),
      http.get(`${api}/checklists/${CL_OFF}`, () => HttpResponse.json(pendingOff)),
      http.post(`${api}/checklists/${CL_OFF}/items/${IT_AST}/complete`, async ({ request }) => {
        const body = (await request.json()) as { returnCondition?: string };
        returnedCondition = body.returnCondition;
        return HttpResponse.json(offChecklist('DONE'));
      }),
    );

    wrap(
      <Routes>
        <Route path="/checklists" element={<ChecklistsPage />} />
        <Route path="/checklists/:id" element={<ChecklistDetailPage />} />
      </Routes>,
      '/checklists',
    );

    await user.click(await screen.findByRole('link', { name: 'Thu hồi LT-001' }));
    await user.click(await screen.findByRole('button', { name: 'Hoàn thành' }));
    expect(await screen.findByText(/Thu hồi tài sản LT-001/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Lưu' }));
    await waitFor(() => {
      expect(returnedCondition).toBe('GOOD');
    });
  });
});
