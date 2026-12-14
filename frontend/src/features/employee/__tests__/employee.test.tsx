import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Employee, EmployeeListItem, EmployeeRequest } from '../api/useEmployees';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const UNIT_ID = '0190f0d6-0000-7000-8000-0000000000u1';

function problem(status: number, code: string) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Error', status, code },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

function record(id: string, overrides: Partial<Employee> = {}): Employee {
  return {
    id,
    code: 'PIG00001',
    companyId: COMPANY_ID,
    unitId: UNIT_ID,
    fullName: 'Nguyễn Văn An',
    dateOfBirth: '1990-05-01',
    gender: 'MALE',
    nationalId: '********0001',
    phone: '0912345678',
    email: 'an@congty.vn',
    hireDate: '2024-01-02',
    jobTitle: 'Kế toán viên',
    bankAccount: '*********9012',
    dependents: [],
    education: [],
    status: 'ACTIVE',
    sensitiveMasked: true,
    version: 0,
    customValues: {},
    ...overrides,
  };
}

interface Backend {
  handlers: HttpHandler[];
  list: EmployeeListItem[];
  sent?: EmployeeRequest;
}

/** In-memory backend; `permissions` of the logged-in account, `mine` its own record. */
function employeeBackend(permissions: string[], mine: Employee | null): Backend {
  const backend: Backend = { handlers: [], list: [] };
  backend.handlers = [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'hr@congty.vn',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, permissions }],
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
    http.get(`${api}/companies/:companyId/units`, () =>
      HttpResponse.json([
        {
          id: UNIT_ID,
          companyId: COMPANY_ID,
          code: 'KT',
          name: 'Kế toán',
          type: 'DEPARTMENT',
          parentId: null,
          version: 0,
        },
      ]),
    ),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({
        content: backend.list,
        page: 0,
        size: 20,
        totalElements: backend.list.length,
        totalPages: 1,
      }),
    ),
    http.post(`${api}/employees`, async ({ request }) => {
      backend.sent = (await request.json()) as EmployeeRequest;
      const { id, code, companyId, unitId, fullName, jobTitle, email, phone, hireDate } = record(
        'e-new',
        { fullName: backend.sent.fullName },
      );
      backend.list.push({
        ...{ id, code, companyId, unitId, fullName, jobTitle, email, phone, hireDate },
        status: 'ACTIVE',
      });
      return HttpResponse.json({ id, code, version: 0 }, { status: 201 });
    }),
    // before /employees/:id, which would match this path too
    http.get(`${api}/employees/custom-fields`, () => HttpResponse.json([])),
    http.get(`${api}/employees/me`, () =>
      mine ? HttpResponse.json(mine) : problem(404, 'EMPLOYEE_PROFILE_NOT_LINKED'),
    ),
    http.get(`${api}/employees/:id`, ({ params }) =>
      HttpResponse.json(record(String(params.id), { fullName: backend.sent?.fullName })),
    ),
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

async function choose(user: UserEvent, label: string, option: string): Promise<void> {
  await user.click(screen.getByRole('combobox', { name: label }));
  const options = await screen.findAllByTitle(option);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${option}`);
  }
  await user.click(last);
}

async function fillRequired(user: UserEvent): Promise<void> {
  // the company is the working company and cannot be changed here (TASK-057 AC6)
  expect(screen.getByRole('combobox', { name: 'Công ty' })).toBeDisabled();
  await choose(user, 'Đơn vị', 'Kế toán (KT)');
  await user.type(screen.getByLabelText('Họ tên'), 'Trần Thị Bình');
  await user.type(screen.getByLabelText('Ngày sinh'), '01/05/1990{Enter}');
  await choose(user, 'Giới tính', 'Nữ');
  await user.type(screen.getByLabelText('Số CCCD'), '001090000001');
  await user.type(screen.getByLabelText('Số điện thoại'), '0912345678');
  await user.type(screen.getByLabelText('Email'), 'binh@congty.vn');
  await user.type(screen.getByLabelText('Ngày vào làm'), '02/01/2024{Enter}');
  await user.type(screen.getByLabelText('Chức danh'), 'Kế toán viên');
}

// a whole UI flow (many renders + typing) outruns vitest's 5 s default on the CI runner with coverage
const FLOW_TIMEOUT = 20_000;
// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
const FIRST_LOAD = { timeout: 10_000 };
describe('employee', () => {
  it(
    'manages employee profiles',
    async () => {
      const mine = record('e-me', { nationalId: '001090000009', sensitiveMasked: false });
      const backend = employeeBackend(
        ['EMPLOYEES:VIEW', 'EMPLOYEES:CREATE', 'EMPLOYEES:UPDATE'],
        mine,
      );
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/employees');

      // AC1: create a record with the required fields
      await user.click(await screen.findByRole('button', { name: 'Thêm hồ sơ' }, FIRST_LOAD));
      // /employees/new is a lazy route: its first load needs the same wait as the list page
      await user.click(await screen.findByRole('button', { name: 'Lưu' }, FIRST_LOAD));
      expect((await screen.findAllByText('Vui lòng nhập thông tin này')).length).toBeGreaterThan(0);
      await fillRequired(user);
      await user.click(screen.getByRole('button', { name: 'Lưu' }));

      // AC3: the new record opens masked, without "Edit" (masks must never be sent back)
      expect(await screen.findByText('********0001')).toBeInTheDocument();
      expect(screen.getByText('Dữ liệu nhạy cảm đã được che')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Sửa' })).not.toBeInTheDocument();
      expect(backend.sent).toMatchObject({
        companyId: COMPANY_ID,
        unitId: UNIT_ID,
        fullName: 'Trần Thị Bình',
        dateOfBirth: '1990-05-01',
        gender: 'FEMALE',
        nationalId: '001090000001',
        hireDate: '2024-01-02',
        taxCode: null,
        dependents: [],
      });

      // back to the list through the breadcrumb (TASK-053 AC11)
      await user.click(
        within(screen.getByRole('navigation', { name: 'Đường dẫn' })).getByRole('link', {
          name: 'Nhân sự',
        }),
      );
      expect(await screen.findByText('PIG00001')).toBeInTheDocument();

      // AC5: my profile is read-only, sensitive fields in full
      const nav = screen.getByRole('navigation', { name: 'Menu chính' });
      // only the group of the current page is open (TASK-056): open "Cá nhân" first
      await user.click(within(nav).getByRole('menuitem', { name: /Cá nhân/ }));
      await user.click(await within(nav).findByRole('link', { name: 'Hồ sơ của tôi' }));
      expect(await screen.findByText('001090000009')).toBeInTheDocument();
      expect(screen.getByText(/Vui lòng liên hệ phòng Nhân sự/)).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Sửa' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'sets the direct manager',
    async () => {
      const backend = employeeBackend(['EMPLOYEES:VIEW', 'EMPLOYEES:CREATE'], null);
      const { id, code, companyId, unitId, jobTitle, email, phone, hireDate } = record('e-boss', {
        code: 'PIG00007',
      });
      backend.list.push({
        ...{ id, code, companyId, unitId, jobTitle, email, phone, hireDate },
        fullName: 'Lê Văn Quản',
        status: 'ACTIVE',
      });
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/employees/new');

      await screen.findByRole('button', { name: 'Lưu' }, FIRST_LOAD);
      await fillRequired(user);
      await choose(user, 'Quản lý trực tiếp', 'Lê Văn Quản (PIG00007)');
      await user.click(screen.getByRole('button', { name: 'Lưu' }));

      await waitFor(() => {
        expect(backend.sent?.managerId).toBe('e-boss');
      });
    },
    FLOW_TIMEOUT,
  );

  it('the profile header has no back link beside the breadcrumb', async () => {
    const backend = employeeBackend(['EMPLOYEES:VIEW'], null);
    server.use(...backend.handlers);
    renderAt('/employees/e-1');

    expect(
      await screen.findByRole('heading', { name: /PIG00001/ }, FIRST_LOAD),
    ).toBeInTheDocument();
    // the sidebar keeps its "Danh sách nhân sự" item; the page itself has no such link
    expect(
      within(screen.getByRole('main')).queryByRole('link', { name: 'Danh sách nhân sự' }),
    ).not.toBeInTheDocument();
    const crumbs = screen.getByRole('navigation', { name: 'Đường dẫn' });
    expect(within(crumbs).getByRole('link', { name: 'Nhân sự' })).toHaveAttribute(
      'href',
      '/employees',
    );
  });

  it('shows the menu by permission', async () => {
    server.use(...employeeBackend([], null).handlers);
    const user = userEvent.setup();
    renderAt('/');

    const nav = await screen.findByRole('navigation', { name: 'Menu chính' });
    // no "Nhân sự" group at all without EMPLOYEES:VIEW
    expect(within(nav).queryByRole('menuitem', { name: /Nhân sự/ })).not.toBeInTheDocument();
    await user.click(within(nav).getByRole('menuitem', { name: /Cá nhân/ }));
    await user.click(await within(nav).findByRole('link', { name: 'Hồ sơ của tôi' }));
    expect(
      await screen.findByText(
        'Tài khoản chưa gắn với hồ sơ nhân viên. Vui lòng liên hệ phòng Nhân sự.',
      ),
    ).toBeInTheDocument();
  });
});
