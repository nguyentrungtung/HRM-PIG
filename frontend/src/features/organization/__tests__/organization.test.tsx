import { QueryClient } from '@tanstack/react-query';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import { buildTree, subtreeIds } from '../api/unitTree';
import type { Company, Unit, UnitRequest } from '../api/useOrganization';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const HANOI_ID = '0190f0d6-0000-7000-8000-0000000000a1';
const CONFLICT = 'Dữ liệu đã được người khác thay đổi. Vui lòng tải lại và sửa lại.';

function problem(status: number, code: string, extra: Record<string, unknown> = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Error', status, code, ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

interface OrgBackend {
  handlers: HttpHandler[];
  companies: Company[];
  units: Unit[];
}

/** In-memory organization backend: one company with branch "Hà Nội" (HN). */
function orgBackend(options: { employeesInUnit?: number } = {}): OrgBackend {
  const companies: Company[] = [
    {
      id: COMPANY_ID,
      code: 'PIG',
      name: 'Công ty PIG',
      employeeCodePrefix: 'PIG',
      weeklyDaysOff: [6, 7],
      approvalReminderHours: 24,
      version: 0,
    },
  ];
  const units: Unit[] = [
    {
      id: HANOI_ID,
      companyId: COMPANY_ID,
      parentId: null,
      code: 'HN',
      name: 'Hà Nội',
      type: 'BRANCH',
      version: 0,
    },
  ];
  let next = 1;
  const handlers = [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'admin@example.com',
        systemAdmin: true,
        permissions: [],
      }),
    ),
    http.get(`${api}/companies`, () => HttpResponse.json(companies)),
    http.post(`${api}/companies`, async ({ request }) => {
      const body = (await request.json()) as Omit<Company, 'id' | 'version'>;
      const created = { ...body, id: `company-${String(next++)}`, version: 0 };
      companies.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.get(`${api}/companies/:companyId/units`, () => HttpResponse.json(units)),
    http.post(`${api}/companies/:companyId/units`, async ({ request }) => {
      const body = (await request.json()) as UnitRequest;
      if (body.parentId && !units.some((u) => u.id === body.parentId)) {
        return problem(422, 'ORG_UNIT_INVALID_PARENT');
      }
      if (units.some((u) => u.code.toLowerCase() === body.code.toLowerCase())) {
        return problem(409, 'ORG_UNIT_CODE_EXISTS');
      }
      const created: Unit = {
        ...body,
        parentId: body.parentId ?? null,
        id: `unit-${String(next++)}`,
        companyId: COMPANY_ID,
        version: 0,
      };
      units.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.delete(`${api}/units/:id`, () =>
      options.employeesInUnit
        ? problem(409, 'ORG_UNIT_HAS_EMPLOYEES', { employeeCount: options.employeesInUnit })
        : new HttpResponse(null, { status: 204 }),
    ),
  ];
  return { handlers, companies, units };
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

function renderAt(path: string): QueryClient {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return queryClient;
}

function renderTree(): QueryClient {
  return renderAt('/to-chuc');
}

/** The open dialog showing `title` (Ant gives every element the same id in tests, so the accessible name is unreliable). */
async function dialogWith(title: string): Promise<HTMLElement> {
  return waitFor(() => {
    const found = screen.getAllByRole('dialog').find((d) => d.textContent.includes(title));
    if (!found) throw new Error(`no dialog showing ${title}`);
    return found;
  });
}

// a whole UI flow (many renders + typing) outruns vitest's 5 s default on the CI runner with coverage
const FLOW_TIMEOUT = 20_000;
// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
const FIRST_LOAD = { timeout: 10_000 };

describe('OrgTreePage', () => {
  it(
    'adds a unit under the selected parent and shows duplicate code error',
    async () => {
      const backend = orgBackend();
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderTree();

      await user.click(await screen.findByText('Hà Nội (HN)', {}, FIRST_LOAD));
      await user.click(screen.getByRole('button', { name: 'Thêm đơn vị dưới "Hà Nội"' }));
      let dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Kế toán');
      await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'KT');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Kế toán (KT)')).toBeInTheDocument();
      expect(backend.units.find((u) => u.code === 'KT')?.parentId).toBe(backend.units[0]?.id);

      await user.click(screen.getByRole('button', { name: 'Thêm đơn vị dưới "Hà Nội"' }));
      dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Kế toán 2');
      await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'kt');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await within(dialog).findByText('Mã đơn vị đã tồn tại')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('shows employee count and no toast when delete is refused', async () => {
    server.use(...orgBackend({ employeesInUnit: 3 }).handlers);
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Xoá' }));
    const confirm = await dialogWith('Xoá đơn vị "Hà Nội"?');
    await user.click(within(confirm).getByRole('button', { name: /Xoá/ }));

    expect(await screen.findByText('Không xoá được: đơn vị còn 3 nhân viên')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.queryByText('Đã xoá đơn vị "Hà Nội"')).not.toBeInTheDocument();
  });

  it('asks before deleting a unit and shows a toast after', async () => {
    const backend = orgBackend();
    let deletes = 0;
    server.use(
      http.delete(`${api}/units/:id`, () => {
        deletes += 1;
        backend.units.splice(0, backend.units.length);
        return new HttpResponse(null, { status: 204 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Xoá' }));
    const confirm = await dialogWith('Xoá đơn vị "Hà Nội"?');
    expect(within(confirm).getByText(/không hoàn tác được/)).toBeInTheDocument();
    expect(deletes).toBe(0);
    await user.click(within(confirm).getByRole('button', { name: /Xoá/ }));

    expect(await screen.findByText('Đã xoá đơn vị "Hà Nội"')).toBeInTheDocument();
    expect(deletes).toBe(1);
  });

  it(
    'shows a toast after each unit change',
    async () => {
      const backend = orgBackend();
      server.use(
        http.put(`${api}/units/:id`, async ({ request }) => {
          const body = (await request.json()) as UnitRequest;
          return HttpResponse.json({ ...backend.units[0], ...body, version: 1 });
        }),
        http.post(`${api}/units/:id/move`, () => HttpResponse.json(backend.units[0])),
        ...backend.handlers,
      );
      const user = userEvent.setup();
      renderTree();

      await user.click(await screen.findByText('Hà Nội (HN)'));
      await user.click(screen.getByRole('button', { name: 'Thêm đơn vị dưới "Hà Nội"' }));
      let dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Kế toán');
      await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'KT');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(await screen.findByText('Đã thêm đơn vị "Kế toán"')).toBeInTheDocument();

      await user.click(screen.getByRole('button', { name: 'Sửa' }));
      dialog = await screen.findByRole('dialog');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));
      expect(await screen.findByText('Đã lưu đơn vị "Hà Nội"')).toBeInTheDocument();

      await user.click(screen.getByRole('button', { name: 'Chuyển đơn vị' }));
      dialog = await screen.findByRole('dialog');
      await user.click(within(dialog).getByRole('button', { name: 'Chuyển đơn vị' }));
      expect(await screen.findByText('Đã chuyển đơn vị "Hà Nội"')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('keeps the parent chosen when the dialog opened', async () => {
    const backend = orgBackend();
    let sent: UnitRequest | undefined;
    server.use(
      http.post(`${api}/companies/:companyId/units`, async ({ request }) => {
        sent = (await request.clone().json()) as UnitRequest;
        return undefined;
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    const queryClient = renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Thêm đơn vị dưới "Hà Nội"' }));
    const dialog = await screen.findByRole('dialog');
    backend.units.splice(0, backend.units.length);
    await act(() => queryClient.invalidateQueries());
    await waitFor(() => {
      expect(screen.queryByText('Hà Nội (HN)')).not.toBeInTheDocument();
    });
    await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Kế toán');
    await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'KT');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await within(dialog).findByText(/Đơn vị cha không hợp lệ/)).toBeInTheDocument();
    expect(sent?.parentId).toBe(HANOI_ID);
    expect(backend.units).toHaveLength(0);
  });

  it('sends the version and reports a conflict', async () => {
    let sent: UnitRequest | undefined;
    server.use(
      ...orgBackend().handlers,
      http.put(`${api}/units/:id`, async ({ request }) => {
        sent = (await request.json()) as UnitRequest;
        return problem(409, 'COMMON_CONFLICT');
      }),
    );
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Sửa' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Tên đơn vị'), ' 2');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText(CONFLICT)).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(sent).toMatchObject({ name: 'Hà Nội 2', version: 0 });
  });
});

describe('CompaniesPage', () => {
  it('creates a company', async () => {
    const backend = orgBackend();
    server.use(...backend.handlers);
    const user = userEvent.setup();
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const router = createMemoryRouter(routes, { initialEntries: ['/to-chuc/cong-ty'] });
    render(
      <AppProviders queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>,
    );

    expect(await screen.findByText('Công ty PIG')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Cơ cấu tổ chức' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Thêm công ty' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Mã công ty'), 'HN2');
    await user.type(within(dialog).getByLabelText('Tên công ty'), 'Công ty Hà Nội 2');
    await user.type(within(dialog).getByLabelText('Tiền tố mã nhân viên'), 'hn');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Công ty Hà Nội 2')).toBeInTheDocument();
    expect(await screen.findByText('Đã thêm công ty "Công ty Hà Nội 2"')).toBeInTheDocument();
    expect(backend.companies.at(-1)).toMatchObject({
      employeeCodePrefix: 'HN',
      weeklyDaysOff: [6, 7],
      approvalReminderHours: 24,
    });
  });

  it('shows a toast after saving a company', async () => {
    const backend = orgBackend();
    server.use(
      http.put(`${api}/companies/:id`, async ({ request }) => {
        const body = (await request.json()) as Partial<Company>;
        return HttpResponse.json({ ...backend.companies[0], ...body, version: 1 });
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderAt('/to-chuc/cong-ty');

    await user.click(await screen.findByRole('button', { name: 'Sửa' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Đã lưu công ty "Công ty PIG"')).toBeInTheDocument();
  });

  it('shows a generic message on network failure', async () => {
    server.use(
      http.post(`${api}/companies`, () => HttpResponse.error()),
      ...orgBackend().handlers,
    );
    const user = userEvent.setup();
    renderAt('/to-chuc/cong-ty');

    await user.click(await screen.findByRole('button', { name: 'Thêm công ty' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Mã công ty'), 'HN2');
    await user.type(within(dialog).getByLabelText('Tên công ty'), 'Công ty Hà Nội 2');
    await user.type(within(dialog).getByLabelText('Tiền tố mã nhân viên'), 'hn');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(
      await within(dialog).findByText('Không lưu được. Vui lòng thử lại.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Công ty PIG')).toBeInTheDocument();
  });

  it('closes a stale company form and reports the conflict', async () => {
    let sent: { version?: number } | undefined;
    server.use(
      http.put(`${api}/companies/:id`, async ({ request }) => {
        sent = (await request.json()) as { version?: number };
        return problem(409, 'COMMON_CONFLICT');
      }),
      ...orgBackend().handlers,
    );
    const user = userEvent.setup();
    renderAt('/to-chuc/cong-ty');

    await user.click(await screen.findByRole('button', { name: 'Sửa' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText(CONFLICT)).toBeInTheDocument();
    expect(sent?.version).toBe(0);
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
  });

  it('shows load error with retry', async () => {
    let failures = 1;
    server.use(
      http.get(`${api}/companies`, () => {
        if (failures > 0) {
          failures -= 1;
          return problem(500, 'COMMON_INTERNAL');
        }
        return undefined;
      }),
      ...orgBackend().handlers,
    );
    const user = userEvent.setup();
    renderAt('/to-chuc/cong-ty');

    expect(await screen.findByText('Không tải được dữ liệu.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Thử lại' }));

    expect(await screen.findByText('Công ty PIG')).toBeInTheDocument();
    expect(screen.queryByText('Không tải được dữ liệu.')).not.toBeInTheDocument();
  });
});

describe('unit tree helpers', () => {
  const unit = (id: string, parentId: string | null): Unit => ({
    id,
    parentId,
    companyId: 'c',
    code: id,
    name: id,
    type: 'DEPARTMENT',
    version: 0,
  });
  const units = [unit('a', null), unit('b', 'a'), unit('c', 'b'), unit('d', null)];

  it('builds the tree and finds a subtree', () => {
    const tree = buildTree(units);

    expect(tree.map((n) => n.unit.id)).toEqual(['a', 'd']);
    expect(tree[0]?.children[0]?.children[0]?.unit.id).toBe('c');
    expect([...subtreeIds(units, 'b')].sort()).toEqual(['b', 'c']);
  });
});
