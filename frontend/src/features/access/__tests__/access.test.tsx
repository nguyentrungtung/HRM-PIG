import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type {
  Account,
  AccountRequest,
  AssignmentRequest,
  Role,
  RoleRequest,
} from '../api/useAccess';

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
  /** Company asked for by each account list load. */
  listedFor: (string | null)[];
  /** Role changes and removals: `PUT|DELETE <account>@<company>`. */
  roleCalls: string[];
  sentAssignment?: AssignmentRequest;
  meLoads: number;
}

/** In-memory backend for an HR user holding USERS:* (not the system administrator). */
function accessBackend(): Backend {
  const backend: Backend = {
    handlers: [],
    listedFor: [],
    roleCalls: [],
    meLoads: 0,
    roles: [role('r-emp', 'Nhân viên', 'SELF'), role('r-man', 'Quản lý', 'UNIT')],
    accounts: [
      {
        id: 'a-1',
        email: 'a@congty.vn',
        status: 'ACTIVE',
        systemAdmin: false,
        role: { roleId: 'r-man', roleName: 'Quản lý', companyId: COMPANY_ID, unitId: 'u-1' },
      },
    ],
  };
  backend.handlers = [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () => {
      backend.meLoads += 1;
      return HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [
          {
            companyId: COMPANY_ID,
            permissions: ['USERS:CREATE', 'USERS:DELETE', 'USERS:UPDATE', 'USERS:VIEW'],
          },
        ],
        scope: { wholeGroup: false, companies: {} },
      });
    }),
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
    http.put(`${api}/roles/:id`, async ({ params, request }) => {
      const body = (await request.json()) as RoleRequest;
      backend.sentRole = body;
      const existing = backend.roles.find((r) => r.id === params.id);
      if (existing) {
        existing.name = body.name;
        existing.scope = body.scope;
        existing.viewSensitive = body.viewSensitive;
        existing.permissions = body.permissions;
        existing.version += 1;
      }
      return HttpResponse.json(existing);
    }),
    http.delete(`${api}/roles/:id`, () =>
      problem(409, 'IDENTITY_ROLE_IN_USE', { accounts: ['a@congty.vn'] }),
    ),
    http.get(`${api}/companies/:companyId/accounts`, ({ params }) => {
      backend.listedFor.push(String(params.companyId));
      return HttpResponse.json(backend.accounts);
    }),
    http.put(`${api}/accounts/:id/companies/:companyId/role`, async ({ params, request }) => {
      backend.roleCalls.push(`PUT ${String(params.id)}@${String(params.companyId)}`);
      backend.sentAssignment = (await request.json()) as AssignmentRequest;
      const account = backend.accounts.find((a) => a.id === params.id);
      const held = backend.roles.find((r) => r.id === backend.sentAssignment?.roleId);
      if (account && held) {
        account.role = { roleId: held.id, roleName: held.name, companyId: COMPANY_ID };
      }
      return HttpResponse.json(account);
    }),
    http.delete(`${api}/accounts/:id/companies/:companyId/role`, ({ params }) => {
      backend.roleCalls.push(`DELETE ${String(params.id)}@${String(params.companyId)}`);
      backend.accounts = backend.accounts.filter((a) => a.id !== params.id);
      return new HttpResponse(null, { status: 204 });
    }),
    http.post(`${api}/companies/:companyId/accounts`, async ({ request }) => {
      const body = (await request.json()) as AccountRequest;
      backend.sentAccount = body;
      backend.accounts.push({
        id: 'a-2',
        email: body.email,
        status: 'PENDING',
        systemAdmin: false,
        role: { roleId: 'r-emp', roleName: 'Nhân viên', companyId: COMPANY_ID },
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

/** The open dialog showing `title` (Ant gives every element the same id in tests, so the accessible name is unreliable). */
async function dialogWith(title: string): Promise<HTMLElement> {
  return waitFor(() => {
    const found = screen.getAllByRole('dialog').find((d) => d.textContent.includes(title));
    if (!found) throw new Error(`no dialog showing ${title}`);
    return found;
  });
}

/** "Thêm vai trò" stays disabled until the companies are loaded. */
async function addRoleButton(): Promise<HTMLElement> {
  const button = await screen.findByRole('button', { name: 'Thêm vai trò' }, FIRST_LOAD);
  await waitFor(() => {
    expect(button).toBeEnabled();
  });
  return button;
}

function rowOf(text: string): HTMLElement {
  const row = screen.getByText(text).closest('tr');
  if (!row) {
    throw new Error(`no row ${text}`);
  }
  return row;
}

// a whole UI flow (many renders + typing) outruns vitest's 5 s default on the CI runner with coverage
const FLOW_TIMEOUT = 20_000;
// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
const FIRST_LOAD = { timeout: 10_000 };
/** Holds a mocked answer until the test lets it go, so a second click and the busy checks land while it is open. */
function heldAnswer(): { wait: () => Promise<void>; release: () => void } {
  let release = (): void => undefined;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  return {
    wait: () => held,
    release: () => {
      release();
    },
  };
}

describe('access', () => {
  it(
    'manages roles and accounts',
    async () => {
      const backend = accessBackend();
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/roles');

      const nav = await screen.findByRole('navigation', { name: 'Menu chính' }, FIRST_LOAD);
      expect(within(nav).getByRole('link', { name: 'Vai trò' })).toBeInTheDocument();
      expect(within(nav).queryByRole('link', { name: 'Cơ cấu tổ chức' })).not.toBeInTheDocument();

      // a new role that may approve requests (US-08 AC1)
      await user.click(await addRoleButton());
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên vai trò'), 'Trưởng ca');
      await user.click(within(dialog).getByRole('checkbox', { name: 'Đơn từ · Duyệt' }));
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Đã thêm vai trò "Trưởng ca"')).toBeInTheDocument();
      expect(backend.sentRole?.permissions).toEqual([{ feature: 'REQUESTS', action: 'APPROVE' }]);

      // a role in use cannot be deleted; the holders are listed (US-08 AC3)
      const manager = screen.getByText('Quản lý').closest('tr');
      if (!manager) {
        throw new Error('no row');
      }
      await user.click(within(manager).getByRole('button', { name: 'Xoá' }));
      const sure = await dialogWith('Xoá vai trò "Quản lý"?');
      await user.click(within(sure).getByRole('button', { name: /Xoá/ }));
      expect(await screen.findByText(/Vai trò đang được gán cho: a@congty.vn/)).toBeInTheDocument();
      expect(screen.queryByText('Đã xoá vai trò "Quản lý"')).not.toBeInTheDocument();

      // invite an account with a role, then lock another one (US-09)
      await user.click(within(nav).getByRole('link', { name: 'Tài khoản' }));
      expect(await screen.findByText('a@congty.vn')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Tạo tài khoản' }));
      const invite = await screen.findByRole('dialog');
      await user.type(within(invite).getByLabelText('Email'), 'b@congty.vn');
      await choose(user, invite, 'Vai trò', 'Nhân viên');
      await user.click(within(invite).getByRole('button', { name: 'Tạo và gửi email kích hoạt' }));

      expect(await screen.findByText('b@congty.vn')).toBeInTheDocument();
      expect(await screen.findByText('Đã tạo tài khoản')).toBeInTheDocument();
      expect(backend.sentAccount).toEqual({ email: 'b@congty.vn', roleId: 'r-emp', unitId: null });
      expect(backend.listedFor).not.toContain(null);
      expect(new Set(backend.listedFor)).toEqual(new Set([COMPANY_ID]));
      expect(screen.getByText('Chờ kích hoạt')).toBeInTheDocument();

      const locked = screen.getByText('a@congty.vn').closest('tr');
      if (!locked) {
        throw new Error('no row');
      }
      await user.click(within(locked).getByRole('button', { name: 'Khoá' }));
      const lock = await dialogWith('Khoá tài khoản "a@congty.vn"?');
      await user.click(within(lock).getByRole('button', { name: /Khoá/ }));
      expect(await within(locked).findByText('Đã khoá')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('offers no copy action on a role', async () => {
    server.use(...accessBackend().handlers);
    renderAt('/roles');

    const row = (await screen.findByText('Nhân viên', {}, FIRST_LOAD)).closest('tr');
    if (!row) {
      throw new Error('no row');
    }
    expect(
      within(row)
        .getAllByRole('button')
        .map((b) => b.textContent),
    ).toEqual(['Sửa', 'Xoá']);
  });

  it(
    'changes the role in the working company',
    async () => {
      const backend = accessBackend();
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/accounts');

      await screen.findByText('a@congty.vn', {}, FIRST_LOAD);
      const initialMeLoads = backend.meLoads;
      await user.click(within(rowOf('a@congty.vn')).getByRole('button', { name: 'Đổi vai trò' }));
      const dialog = await dialogWith('Đổi vai trò');
      // one role, no list of company × role rows (TASK-057 AC3)
      expect(
        within(dialog).queryByRole('button', { name: 'Thêm vai trò' }),
      ).not.toBeInTheDocument();
      expect(within(dialog).getAllByRole('combobox')).toHaveLength(2); // role + unit of a UNIT role
      await choose(user, dialog, 'Vai trò', 'Nhân viên');
      expect(within(dialog).getAllByRole('combobox')).toHaveLength(1);
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Đã đổi vai trò')).toBeInTheDocument();
      expect(backend.roleCalls).toEqual([`PUT a-1@${COMPANY_ID}`]);
      expect(backend.sentAssignment).toEqual({ roleId: 'r-emp', unitId: null });
      expect(await within(rowOf('a@congty.vn')).findByText('Nhân viên')).toBeInTheDocument();
      await waitFor(() => {
        expect(backend.meLoads).toBeGreaterThan(initialMeLoads);
      });
    },
    FLOW_TIMEOUT,
  );

  it('removes an account from the working company after confirming', async () => {
    const backend = accessBackend();
    server.use(...backend.handlers);
    const user = userEvent.setup();
    renderAt('/accounts');

    await screen.findByText('a@congty.vn', {}, FIRST_LOAD);
    await user.click(within(rowOf('a@congty.vn')).getByRole('button', { name: 'Gỡ khỏi công ty' }));
    const sure = await dialogWith('Gỡ "a@congty.vn" khỏi công ty này?');
    expect(backend.roleCalls).toEqual([]);
    await user.click(within(sure).getByRole('button', { name: /Gỡ khỏi công ty/ }));

    expect(await screen.findByText('Đã gỡ "a@congty.vn" khỏi công ty')).toBeInTheDocument();
    expect(backend.roleCalls).toEqual([`DELETE a-1@${COMPANY_ID}`]);
    await waitFor(() => {
      expect(screen.queryByText('a@congty.vn')).not.toBeInTheDocument();
    });
  });

  it('asks before deleting a role and shows a toast after', async () => {
    const backend = accessBackend();
    let deletes = 0;
    server.use(
      http.delete(`${api}/roles/:id`, () => {
        deletes += 1;
        backend.roles.splice(1, 1);
        return new HttpResponse(null, { status: 204 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderAt('/roles');

    await screen.findByText('Quản lý', {}, FIRST_LOAD);
    await user.click(within(rowOf('Quản lý')).getByRole('button', { name: 'Xoá' }));
    const sure = await dialogWith('Xoá vai trò "Quản lý"?');
    expect(within(sure).getByText(/không hoàn tác được/)).toBeInTheDocument();
    expect(deletes).toBe(0);
    await user.click(within(sure).getByRole('button', { name: /Xoá/ }));

    expect(await screen.findByText('Đã xoá vai trò "Quản lý"')).toBeInTheDocument();
    expect(deletes).toBe(1);
  });

  it('shows the error and no toast when deleting a role fails', async () => {
    server.use(...accessBackend().handlers);
    const user = userEvent.setup();
    renderAt('/roles');

    await screen.findByText('Quản lý', {}, FIRST_LOAD);
    await user.click(within(rowOf('Quản lý')).getByRole('button', { name: 'Xoá' }));
    const sure = await dialogWith('Xoá vai trò "Quản lý"?');
    await user.click(within(sure).getByRole('button', { name: /Xoá/ }));

    expect(await screen.findByText(/Vai trò đang được gán cho: a@congty.vn/)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.queryByText('Đã xoá vai trò "Quản lý"')).not.toBeInTheDocument();
  });

  it('shows a toast after saving a role', async () => {
    server.use(...accessBackend().handlers);
    const user = userEvent.setup();
    renderAt('/roles');

    await user.click(await addRoleButton());
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Tên vai trò'), 'Kế toán');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Đã thêm vai trò "Kế toán"')).toBeInTheDocument();
  });

  it('shows no toast when saving a role fails', async () => {
    server.use(
      http.post(`${api}/companies/:companyId/roles`, () =>
        problem(422, 'COMMON_VALIDATION', { errors: [] }),
      ),
      ...accessBackend().handlers,
    );
    const user = userEvent.setup();
    renderAt('/roles');

    await user.click(await addRoleButton());
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Tên vai trò'), 'Kế toán');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await within(dialog).findByRole('alert')).toBeInTheDocument();
    expect(screen.queryByText('Đã thêm vai trò "Kế toán"')).not.toBeInTheDocument();
  });

  it('asks before locking an account', async () => {
    const backend = accessBackend();
    let locks = 0;
    server.use(
      http.post(`${api}/accounts/:id/lock`, () => {
        locks += 1;
        const account = backend.accounts[0];
        if (account) account.status = 'DISABLED';
        return new HttpResponse(null, { status: 204 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderAt('/accounts');

    await screen.findByText('a@congty.vn', {}, FIRST_LOAD);
    await user.click(within(rowOf('a@congty.vn')).getByRole('button', { name: 'Khoá' }));
    let lock = await dialogWith('Khoá tài khoản "a@congty.vn"?');
    expect(within(lock).getByText(/không đăng nhập được/)).toBeInTheDocument();
    await user.click(within(lock).getByRole('button', { name: 'Huỷ' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(locks).toBe(0);

    await user.click(within(rowOf('a@congty.vn')).getByRole('button', { name: 'Khoá' }));
    lock = await dialogWith('Khoá tài khoản "a@congty.vn"?');
    await user.click(within(lock).getByRole('button', { name: /Khoá/ }));

    expect(await screen.findByText('Đã khoá tài khoản "a@congty.vn"')).toBeInTheDocument();
    expect(locks).toBe(1);
  });

  it('unlocks without asking', async () => {
    const backend = accessBackend();
    const first = backend.accounts[0];
    if (first) first.status = 'DISABLED';
    let unlocks = 0;
    server.use(
      http.post(`${api}/accounts/:id/unlock`, () => {
        unlocks += 1;
        if (first) first.status = 'ACTIVE';
        return new HttpResponse(null, { status: 204 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderAt('/accounts');

    await screen.findByText('a@congty.vn', {}, FIRST_LOAD);
    await user.click(within(rowOf('a@congty.vn')).getByRole('button', { name: 'Mở khoá' }));

    expect(await screen.findByText('Đã mở khoá tài khoản')).toBeInTheDocument();
    expect(unlocks).toBe(1);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('keeps the unlock button busy and sends once', async () => {
    const backend = accessBackend();
    const first = backend.accounts[0];
    if (first) first.status = 'DISABLED';
    let unlocks = 0;
    const answer = heldAnswer();
    server.use(
      http.post(`${api}/accounts/:id/unlock`, async () => {
        unlocks += 1;
        await answer.wait();
        if (first) first.status = 'ACTIVE';
        return new HttpResponse(null, { status: 204 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderAt('/accounts');

    await screen.findByText('a@congty.vn', {}, FIRST_LOAD);
    const unlock = within(rowOf('a@congty.vn')).getByRole('button', { name: 'Mở khoá' });
    await user.click(unlock);
    await user.click(unlock);

    await waitFor(() => {
      expect(unlock).toHaveClass('ant-btn-loading');
    });
    answer.release();
    expect(await screen.findByText('Đã mở khoá tài khoản')).toBeInTheDocument();
    expect(unlocks).toBe(1);
  });

  it('keeps only the clicked resend button busy', async () => {
    const backend = accessBackend();
    for (const id of ['a-p1', 'a-p2']) {
      backend.accounts.push({
        id,
        email: `${id}@congty.vn`,
        status: 'PENDING',
        systemAdmin: false,
        role: null,
      });
    }
    let invites = 0;
    const answer = heldAnswer();
    server.use(
      http.post(`${api}/accounts/:id/invitation`, async () => {
        invites += 1;
        await answer.wait();
        return new HttpResponse(null, { status: 204 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderAt('/accounts');

    await screen.findByText('a-p1@congty.vn', {}, FIRST_LOAD);
    const resend = (email: string): HTMLElement =>
      within(rowOf(email)).getByRole('button', { name: /Gửi lại email/ });
    await user.click(resend('a-p1@congty.vn'));
    await user.click(resend('a-p1@congty.vn'));

    await waitFor(() => {
      expect(resend('a-p1@congty.vn')).toHaveClass('ant-btn-loading');
    });
    expect(resend('a-p2@congty.vn')).not.toHaveClass('ant-btn-loading');
    expect(resend('a-p2@congty.vn')).toBeEnabled();
    answer.release();
    expect(await screen.findByText('Đã gửi lại email kích hoạt')).toBeInTheDocument();
    expect(invites).toBe(1);
  });

  it('explains why the system admin row has no actions', async () => {
    const backend = accessBackend();
    backend.accounts.push({
      id: 'a-admin',
      email: 'admin@congty.vn',
      status: 'ACTIVE',
      systemAdmin: true,
      role: null,
    });
    server.use(...backend.handlers);
    const user = userEvent.setup();
    renderAt('/accounts');

    await screen.findByText('admin@congty.vn', {}, FIRST_LOAD);
    const row = rowOf('admin@congty.vn');
    expect(within(row).queryByRole('button')).not.toBeInTheDocument();
    await user.hover(within(row).getByText('—'));
    expect(await screen.findByRole('tooltip')).toHaveTextContent(
      'Không thể thao tác trên tài khoản quản trị hệ thống',
    );
  });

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
    renderAt('/activate?token=tok');

    await user.type(await screen.findByLabelText('Mật khẩu mới'), 'mat-khau-moi-1');
    await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'mat-khau-moi-1');
    await user.click(screen.getByRole('button', { name: 'Kích hoạt' }));

    expect(await screen.findByText('Tài khoản đã được kích hoạt')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Đến trang đăng nhập' })).toHaveAttribute(
      'href',
      '/login',
    );
  });

  it('shows an invalid link and a password mismatch', async () => {
    server.use(
      http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
      http.post(`${api}/auth/activate`, () => problem(400, 'IDENTITY_TOKEN_INVALID')),
    );
    const user = userEvent.setup();
    renderAt('/activate?token=old');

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
      http.get(`${api}/companies/:companyId/accounts`, () =>
        problem(401, 'COMMON_UNAUTHENTICATED'),
      ),
      ...accessBackend().handlers,
    );
    renderAt('/accounts');

    expect(
      await screen.findByRole('heading', { name: 'Đăng nhập' }, { timeout: 3000 }),
    ).toBeInTheDocument();
  });

  it(
    'edits a role to add or clear all permissions and refreshes me',
    async () => {
      const backend = accessBackend();
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/roles');

      await addRoleButton();
      await screen.findByText('Nhân viên');
      const initialMeLoads = backend.meLoads;

      // Grant ATTENDANCE:VIEW onto Nhân viên
      await user.click(within(rowOf('Nhân viên')).getByRole('button', { name: 'Sửa' }));
      let dialog = await dialogWith('Sửa vai trò');
      await user.click(within(dialog).getByRole('checkbox', { name: 'Chấm công · Xem' }));
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Đã lưu vai trò "Nhân viên"')).toBeInTheDocument();
      expect(backend.sentRole?.permissions).toEqual([{ feature: 'ATTENDANCE', action: 'VIEW' }]);
      await waitFor(() => {
        expect(backend.meLoads).toBeGreaterThan(initialMeLoads);
      });

      // Uncheck to clear all permissions ([]) and verify /auth/me refreshes again
      const afterGrantMeLoads = backend.meLoads;
      await user.click(within(rowOf('Nhân viên')).getByRole('button', { name: 'Sửa' }));
      dialog = await dialogWith('Sửa vai trò');
      await user.click(within(dialog).getByRole('checkbox', { name: 'Chấm công · Xem' }));
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(backend.sentRole?.permissions).toEqual([]);
      });
      await waitFor(() => {
        expect(backend.meLoads).toBeGreaterThan(afterGrantMeLoads);
      });

      // Navigate to accounts and change an account role -> /auth/me also refreshes via useChangeAccount
      await user.click(screen.getByRole('link', { name: 'Tài khoản' }));
      await screen.findByText('a@congty.vn');
      const beforeAccountChangeMeLoads = backend.meLoads;
      await user.click(within(rowOf('a@congty.vn')).getByRole('button', { name: 'Đổi vai trò' }));
      const accountDialog = await dialogWith('Đổi vai trò');
      await choose(user, accountDialog, 'Vai trò', 'Nhân viên');
      await user.click(within(accountDialog).getByRole('button', { name: 'Lưu' }));
      await waitFor(() => {
        expect(backend.meLoads).toBeGreaterThan(beforeAccountChangeMeLoads);
      });
    },
    FLOW_TIMEOUT,
  );
});
