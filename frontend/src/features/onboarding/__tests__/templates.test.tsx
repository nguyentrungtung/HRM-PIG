import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import type { CurrentAccount } from '../../identity';
import { ChecklistTemplatesPage } from '../pages/ChecklistTemplatesPage';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const ROLE_IT = '0190f0d6-0000-7000-8000-0000000000a1';

const me: CurrentAccount = {
  id: '0190f0d6-0000-7000-8000-000000000001',
  email: 'hr@example.com',
  systemAdmin: false,
  companies: [
    {
      companyId: COMPANY_ID,
      permissions: ['ONBOARDING:VIEW', 'ONBOARDING:CREATE', 'ONBOARDING:UPDATE'],
    },
  ],
  scope: { wholeGroup: false, companies: {} },
};

const server = setupServer(
  http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
  http.get(`${api}/auth/me`, () => HttpResponse.json(me)),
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
  http.get(`${api}/companies/:id/onboarding-assignees`, () =>
    HttpResponse.json({ roles: [{ id: ROLE_IT, name: 'IT', templateCode: null }], employees: [] }),
  ),
  http.get(`${api}/companies/:id/onboarding-templates`, () => HttpResponse.json([])),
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

function renderPage() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <AppProviders queryClient={qc}>
      <MemoryRouter>
        <ChecklistTemplatesPage />
      </MemoryRouter>
    </AppProviders>,
  );
}

describe('ChecklistTemplatesPage', () => {
  it('shows empty state and blocks saving an item without assignee (AC2)', async () => {
    const user = userEvent.setup();
    let postCalled = false;
    server.use(
      http.post(`${api}/companies/:id/onboarding-templates`, () => {
        postCalled = true;
        return HttpResponse.json({}, { status: 201 });
      }),
    );

    renderPage();
    expect(await screen.findByText('Chưa có mẫu checklist nào')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Thêm mẫu/ }));
    await user.type(await screen.findByLabelText('Tên mẫu'), 'Tiếp nhận chuẩn');
    await user.type(screen.getByLabelText('Tên việc'), 'Cấp laptop');
    await user.click(screen.getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Vui lòng chọn người phụ trách')).toBeInTheDocument();
    expect(postCalled).toBe(false);
  });

  it('creates a template with role assignee and reloads the list', async () => {
    const user = userEvent.setup();
    let savedBody: Record<string, unknown> | undefined;
    server.use(
      http.post(`${api}/companies/:id/onboarding-templates`, async ({ request }) => {
        savedBody = (await request.json()) as Record<string, unknown>;
        return HttpResponse.json(
          {
            id: '0190f0d6-0000-7000-8000-0000000000t1',
            companyId: COMPANY_ID,
            kind: 'ONBOARDING',
            name: 'Tiếp nhận chuẩn',
            description: null,
            active: true,
            isDefault: true,
            assetReturnRoleId: null,
            assetReturnRoleName: null,
            items: [
              {
                id: '0190f0d6-0000-7000-8000-0000000000i1',
                title: 'Cấp laptop',
                description: null,
                assigneeKind: 'ROLE',
                assigneeRoleId: ROLE_IT,
                assigneeEmployeeId: null,
                assigneeName: 'IT',
                dueOffsetDays: 0,
              },
            ],
            version: 0,
          },
          { status: 201 },
        );
      }),
    );

    renderPage();
    await user.click(await screen.findByRole('button', { name: /Thêm mẫu/ }));
    await user.type(await screen.findByLabelText('Tên mẫu'), 'Tiếp nhận chuẩn');
    await user.type(screen.getByLabelText('Tên việc'), 'Cấp laptop');
    const roleSelect = screen.getByLabelText('Vai trò / Nhân viên');
    await user.click(roleSelect);
    await user.click(await screen.findByText('IT'));
    await user.click(screen.getByRole('button', { name: 'Lưu' }));

    await waitFor(() => {
      expect(savedBody).toBeDefined();
    });
    expect(savedBody?.name).toBe('Tiếp nhận chuẩn');
  });
});
