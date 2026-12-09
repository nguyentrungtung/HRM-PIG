import { QueryClient } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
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
      HttpResponse.json({ id: 'me', email: 'admin@example.com', systemAdmin: true }),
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

function renderTree() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/to-chuc'] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('OrgTreePage', () => {
  it('adds a unit under the selected parent and shows duplicate code error', async () => {
    const backend = orgBackend();
    server.use(...backend.handlers);
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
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
  });

  it('shows employee count when delete is refused', async () => {
    server.use(...orgBackend({ employeesInUnit: 3 }).handlers);
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)'));
    await user.click(screen.getByRole('button', { name: 'Xoá' }));
    const confirm = await screen.findByRole('tooltip');
    await user.click(within(confirm).getByRole('button', { name: 'Xoá' }));

    expect(await screen.findByText('Không xoá được: đơn vị còn 3 nhân viên')).toBeInTheDocument();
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
    expect(backend.companies.at(-1)).toMatchObject({
      employeeCodePrefix: 'HN',
      weeklyDaysOff: [6, 7],
      approvalReminderHours: 24,
    });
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
