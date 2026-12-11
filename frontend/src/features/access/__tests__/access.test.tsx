import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Account, AccountRequest, Role, RoleRequest } from '../api/useAccess';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';

function problem(status: number, code: string, extra: Record<string, unknown> = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Error', status, code, ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

function role(id: string, name: string, scope: Role['scope']): Role {
  return {
    id,
    companyId: COMPANY_ID,
    name,
    scope,
    viewSensitive: false,
    permissions: [],
    version: 0,
  };
}

interface Backend {
  handlers: HttpHandler[];
  roles: Role[];
  accounts: Account[];
  sentRole?: RoleRequest;
  sentAccount?: AccountRequest;
}

/** In-memory backend for an HR user holding USERS:* (not the system administrator). */
function accessBackend(): Backend {
  const backend: Backend = {
    handlers: [],
    roles: [role('r-emp', 'Nhân viên', 'SELF'), role('r-man', 'Quản lý', 'UNIT')],
    accounts: [
      {
        id: 'a-1',
        email: 'a@congty.vn',
        status: 'ACTIVE',
        systemAdmin: false,
        assignments: [
          { roleId: 'r-man', roleName: 'Quản lý', companyId: COMPANY_ID, unitId: 'u-1' },
        ],
      },
    ],
  };
  backend.handlers = [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        permissions: ['USERS:CREATE', 'USERS:DELETE', 'USERS:UPDATE', 'USERS:VIEW'],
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
    http.get(`${api}/companies/:companyId/roles`, () => HttpResponse.json(backend.roles)),
    http.post(`${api}/companies/:companyId/roles`, async ({ request }) => {
      const body = (await request.json()) as RoleRequest;
      backend.sentRole = body;
      const created = { ...role('r-new', body.name, body.scope), permissions: body.permissions };
      backend.roles.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.delete(`${api}/roles/:id`, () =>
      problem(409, 'IDENTITY_ROLE_IN_USE', { accounts: ['a@congty.vn'] }),
    ),
    http.get(`${api}/accounts`, () => HttpResponse.json(backend.accounts)),
    http.post(`${api}/accounts`, async ({ request }) => {
      const body = (await request.json()) as AccountRequest;
      backend.sentAccount = body;
      backend.accounts.push({
        id: 'a-2',
        email: body.email,
        status: 'PENDING',
        systemAdmin: false,
        assignments: [{ roleId: 'r-emp', roleName: 'Nhân viên', companyId: COMPANY_ID }],
      });
      return HttpResponse.json(backend.accounts.at(-1), { status: 201 });
    }),
    http.post(`${api}/accounts/:id/lock`, ({ params }) => {
      const account = backend.accounts.find((a) => a.id === params.id);
      if (account) {
        account.status = 'DISABLED';
      }
      return new HttpResponse(null, { status: 204 });
    }),
  ];
  return backend;
}

const server = setupServer();

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderAt(path: string): void {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

async function choose(user: UserEvent, scope: HTMLElement, label: string, option: string) {
  await user.click(within(scope).getByRole('combobox', { name: label }));
  const options = await screen.findAllByTitle(option);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${option}`);
  }
  await user.click(last);
}

// a whole UI flow (many renders + typing) outruns vitest's 5 s default on the CI runner with coverage
const FLOW_TIMEOUT = 20_000;
// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
const FIRST_LOAD = { timeout: 10_000 };
describe('access', () => {
  it(
    'manages roles and accounts',
    async () => {
      const backend = accessBackend();
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/phan-quyen/vai-tro');

      const nav = await screen.findByRole('navigation', { name: 'Menu chính' });
      expect(within(nav).getByRole('link', { name: 'Vai trò' })).toBeInTheDocument();
      expect(within(nav).queryByRole('link', { name: 'Cơ cấu tổ chức' })).not.toBeInTheDocument();

      // copy "Nhân viên" and grant approving requests (US-08 AC4)
      const employee = (await screen.findByText('Nhân viên', {}, FIRST_LOAD)).closest('tr');
      if (!employee) {
        throw new Error('no row');
      }
      await user.click(within(employee).getByRole('button', { name: 'Nhân bản' }));
      const dialog = await screen.findByRole('dialog');
      expect(within(dialog).getByLabelText('Tên vai trò')).toHaveValue('Nhân viên (bản sao)');
      await user.click(within(dialog).getByRole('checkbox', { name: 'Đơn từ · Duyệt' }));
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Nhân viên (bản sao)')).toBeInTheDocument();
      expect(backend.sentRole?.permissions).toEqual([{ feature: 'REQUESTS', action: 'APPROVE' }]);

      // a role in use cannot be deleted; the holders are listed (US-08 AC3)
      const manager = screen.getByText('Quản lý').closest('tr');
      if (!manager) {
        throw new Error('no row');
      }
      await user.click(within(manager).getByRole('button', { name: 'Xoá' }));
      await user.click(
        within(await screen.findByRole('tooltip')).getByRole('button', { name: 'Xoá' }),
      );
      expect(await screen.findByText(/Vai trò đang được gán cho: a@congty.vn/)).toBeInTheDocument();

      // invite an account with a role, then lock another one (US-09)
      await user.click(within(nav).getByRole('link', { name: 'Tài khoản' }));
      expect(await screen.findByText('a@congty.vn')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Tạo tài khoản' }));
      const invite = await screen.findByRole('dialog');
      await user.type(within(invite).getByLabelText('Email'), 'b@congty.vn');
      await choose(user, invite, 'Công ty', 'Công ty PIG');
      await choose(user, invite, 'Vai trò', 'Nhân viên');
      await user.click(within(invite).getByRole('button', { name: 'Tạo và gửi email kích hoạt' }));

      expect(await screen.findByText('b@congty.vn')).toBeInTheDocument();
      expect(backend.sentAccount).toEqual({
        email: 'b@congty.vn',
        assignments: [{ roleId: 'r-emp', unitId: null }],
      });
      expect(screen.getByText('Chờ kích hoạt')).toBeInTheDocument();

      const locked = screen.getByText('a@congty.vn').closest('tr');
      if (!locked) {
        throw new Error('no row');
      }
      await user.click(within(locked).getByRole('button', { name: 'Khoá' }));
      expect(await within(locked).findByText('Đã khoá')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('activates an invited account once', async () => {
    let used = false;
    server.use(
      http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
      http.post(`${api}/auth/activate`, async ({ request }) => {
        const body = (await request.json()) as { token: string; password: string };
        if (used || body.token !== 'tok') {
          return problem(400, 'IDENTITY_TOKEN_INVALID');
        }
        used = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const user = userEvent.setup();
    renderAt('/kich-hoat?token=tok');

    await user.type(await screen.findByLabelText('Mật khẩu mới'), 'mat-khau-moi-1');
    await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'mat-khau-moi-1');
    await user.click(screen.getByRole('button', { name: 'Kích hoạt' }));

    expect(await screen.findByText('Tài khoản đã được kích hoạt')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Đến trang đăng nhập' })).toHaveAttribute(
      'href',
      '/dang-nhap',
    );
  });

  it('shows an invalid link and a password mismatch', async () => {
    server.use(
      http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
      http.post(`${api}/auth/activate`, () => problem(400, 'IDENTITY_TOKEN_INVALID')),
    );
    const user = userEvent.setup();
    renderAt('/kich-hoat?token=old');

    await user.type(await screen.findByLabelText('Mật khẩu mới'), 'mat-khau-moi-1');
    await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'khac-hoan-toan');
    await user.click(screen.getByRole('button', { name: 'Kích hoạt' }));
    expect(await screen.findByText('Hai mật khẩu không khớp')).toBeInTheDocument();

    await user.clear(screen.getByLabelText('Nhập lại mật khẩu'));
    await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'mat-khau-moi-1');
    await user.click(screen.getByRole('button', { name: 'Kích hoạt' }));
    expect(await screen.findByText(/Liên kết kích hoạt không hợp lệ/)).toBeInTheDocument();
  });

  it('goes back to the login page when the session ends (locked account)', async () => {
    // /auth/me keeps answering 200: only the 401 of another call may end the session in the UI
    server.use(
      http.get(`${api}/accounts`, () => problem(401, 'COMMON_UNAUTHENTICATED')),
      ...accessBackend().handlers,
    );
    renderAt('/phan-quyen/tai-khoan');

    expect(
      await screen.findByRole('heading', { name: 'Đăng nhập' }, { timeout: 3000 }),
    ).toBeInTheDocument();
  });
});
