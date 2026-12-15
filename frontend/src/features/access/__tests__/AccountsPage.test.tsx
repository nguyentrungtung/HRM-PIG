import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Account } from '../api/useAccess';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const FIRST_LOAD = { timeout: 10_000 };

const accounts: Account[] = [
  {
    id: 'a-1',
    email: 'a@congty.vn',
    status: 'ACTIVE',
    systemAdmin: false,
    role: { roleId: 'r-1', roleName: 'Nhân viên', companyId: COMPANY_ID },
  },
  {
    id: 'a-2',
    email: 'left@congty.vn',
    status: 'DISABLED',
    systemAdmin: false,
    role: { roleId: 'r-1', roleName: 'Nhân viên', companyId: COMPANY_ID },
    disabledReason: 'LEFT',
    deactivateAfter: '2026-04-30',
  },
];

const server = setupServer();
let revoked: string[] = [];

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  revoked = [];
});
afterAll(() => {
  server.close();
});

function useBackend(): void {
  server.use(
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions: ['USERS:UPDATE', 'USERS:VIEW'] }],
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
    http.get(`${api}/companies/:companyId/units`, () => HttpResponse.json([])),
    http.get(`${api}/companies/:companyId/roles`, () => HttpResponse.json([])),
    http.get(`${api}/companies/:companyId/accounts`, () => HttpResponse.json(accounts)),
    http.post(`${api}/accounts/:id/sessions/revoke`, ({ params }) => {
      revoked.push(String(params.id));
      return new HttpResponse(null, { status: 204 });
    }),
  );
}

function renderAccounts(): void {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/accounts'] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

function rowOf(text: string): HTMLElement {
  const row = screen.getByText(text).closest('tr');
  if (!row) throw new Error(`no row ${text}`);
  return row;
}

describe('AccountsPage', () => {
  it('revokeSessionsAndLeftLabel: signs an account out everywhere after confirming; shows who left', async () => {
    useBackend();
    const user = userEvent.setup();
    renderAccounts();

    await screen.findByText('a@congty.vn', {}, FIRST_LOAD);
    expect(within(rowOf('left@congty.vn')).getByText('Đã khoá (nghỉ việc)')).toBeInTheDocument();
    expect(within(rowOf('a@congty.vn')).getByText('Đang hoạt động')).toBeInTheDocument();
    // a locked account has no sessions to end
    expect(
      within(rowOf('left@congty.vn')).queryByRole('button', { name: 'Thu hồi mọi phiên' }),
    ).not.toBeInTheDocument();

    await user.click(
      within(rowOf('a@congty.vn')).getByRole('button', { name: 'Thu hồi mọi phiên' }),
    );
    const dialog = await waitFor(() => {
      const found = screen
        .getAllByRole('dialog')
        .find((d) => d.textContent.includes('Thu hồi mọi phiên của "a@congty.vn"?'));
      if (!found) throw new Error('no dialog');
      return found;
    });
    expect(within(dialog).getByText(/vẫn đăng nhập lại được/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: /Thu hồi/ }));

    expect(await screen.findByText('Đã thu hồi mọi phiên của "a@congty.vn"')).toBeInTheDocument();
    expect(revoked).toEqual(['a-1']);
  }, 20_000);
});
