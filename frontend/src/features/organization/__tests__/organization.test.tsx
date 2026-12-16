import { QueryClient } from '@tanstack/react-query';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import { buildTree, dropParent, dropZone, subtreeIds } from '../api/unitTree';
import type { Company, Unit, UnitRequest } from '../api/useOrganization';

interface MoveUnitRequest {
  parentId: string | null;
}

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
        companies: [],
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
  return renderAt('/units');
}

/** The open dialog showing `title` (Ant gives every element the same id in tests, so the accessible name is unreliable). */
async function dialogWith(title: string): Promise<HTMLElement> {
  return waitFor(() => {
    const found = screen.getAllByRole('dialog').find((d) => d.textContent.includes(title));
    if (!found) throw new Error(`no dialog showing ${title}`);
    return found;
  });
}

/** "Hà Nội" with two departments: "Kinh doanh" (KD) and "Kế toán" (KT). */
function withDepartments(backend: OrgBackend): void {
  for (const [code, name] of [
    ['KD', 'Kinh doanh'],
    ['KT', 'Kế toán'],
  ] as const) {
    backend.units.push({
      id: `unit-${code}`,
      companyId: COMPANY_ID,
      parentId: HANOI_ID,
      code,
      name,
      type: 'DEPARTMENT',
      version: 0,
    });
  }
}

/** Drags the tree row showing `from` and drops it onto the row showing `onto` (HTML5 drag events, as the browser sends). */
function dragOnto(from: string, onto: string): void {
  const row = (text: string): HTMLElement => {
    const found = screen.getByText(text).closest<HTMLElement>('.ant-tree-treenode');
    if (!found) throw new Error(`no tree row for ${text}`);
    return found;
  };
  const source = row(from);
  const target = row(onto);
  fireEvent.dragStart(source);
  fireEvent.dragEnter(target);
  fireEvent.dragOver(target);
  fireEvent.drop(target);
  fireEvent.dragEnd(source);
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

  it('shows the tree of the working company', async () => {
    const backend = orgBackend();
    const feed = {
      ...backend.companies[0],
      id: 'feed',
      code: 'FEED',
      name: 'Công ty FEED',
    } as Company;
    backend.companies.push(feed);
    const asked: string[] = [];
    server.use(
      http.get(`${api}/companies/:companyId/units`, ({ params }) => {
        asked.push(String(params.companyId));
        return HttpResponse.json([]);
      }),
      ...backend.handlers,
    );
    window.localStorage.setItem('workspace:company:me', 'feed');
    renderTree();

    expect(
      await screen.findByRole('combobox', { name: 'Công ty đang làm việc' }, FIRST_LOAD),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(asked).toEqual(['feed']);
    });
    expect(screen.queryByRole('combobox', { name: 'Công ty' })).not.toBeInTheDocument();
    window.localStorage.clear();
  });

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

    await user.click(await screen.findByText('Hà Nội (HN)', {}, FIRST_LOAD));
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

  it('moves a unit by drag and drop after confirming', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    const moves: { id: string; body: MoveUnitRequest }[] = [];
    server.use(
      http.post(`${api}/units/:id/move`, async ({ params, request }) => {
        const body = (await request.json()) as MoveUnitRequest;
        moves.push({ id: String(params.id), body });
        const unit = backend.units.find((u) => u.id === params.id);
        if (unit) unit.parentId = body.parentId ?? null;
        return HttpResponse.json(unit);
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderTree();

    await screen.findByText('Kế toán (KT)', {}, FIRST_LOAD);
    dragOnto('Kế toán (KT)', 'Kinh doanh (KD)');
    const confirm = await dialogWith('Chuyển "Kế toán" vào "Kinh doanh"?');
    expect(moves).toHaveLength(0);
    await user.click(within(confirm).getByRole('button', { name: /Chuyển/ }));

    expect(await screen.findByText('Đã chuyển đơn vị "Kế toán"')).toBeInTheDocument();
    expect(moves).toEqual([{ id: 'unit-KT', body: { parentId: 'unit-KD' } }]);
  });

  it('does not move a unit when the drop is cancelled', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    let moves = 0;
    server.use(
      http.post(`${api}/units/:id/move`, () => {
        moves += 1;
        return HttpResponse.json(backend.units[0]);
      }),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderTree();

    await screen.findByText('Kế toán (KT)', {}, FIRST_LOAD);
    dragOnto('Kế toán (KT)', 'Kinh doanh (KD)');
    const confirm = await dialogWith('Chuyển "Kế toán" vào "Kinh doanh"?');
    await user.click(within(confirm).getByRole('button', { name: 'Huỷ' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(moves).toBe(0);
  });

  it('explains a drop that changes nothing', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    let moves = 0;
    server.use(
      http.post(`${api}/units/:id/move`, () => {
        moves += 1;
        return HttpResponse.json(backend.units[0]);
      }),
      ...backend.handlers,
    );
    renderTree();

    await screen.findByText('Kế toán (KT)', {}, FIRST_LOAD);
    // Kế toán already sits under Hà Nội: dropping it there moves nothing
    dragOnto('Kế toán (KT)', 'Hà Nội (HN)');

    expect(
      await screen.findByText(
        '"Kế toán" đã ở đây. Thả lên giữa một đơn vị khác để chuyển vào trong.',
      ),
    ).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(moves).toBe(0);
  });

  it('shows the error and no toast when a drop is refused', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    server.use(
      http.post(`${api}/units/:id/move`, () => problem(422, 'ORG_UNIT_INVALID_PARENT')),
      ...backend.handlers,
    );
    const user = userEvent.setup();
    renderTree();

    await screen.findByText('Kế toán (KT)', {}, FIRST_LOAD);
    dragOnto('Kế toán (KT)', 'Kinh doanh (KD)');
    const confirm = await dialogWith('Chuyển "Kế toán" vào "Kinh doanh"?');
    await user.click(within(confirm).getByRole('button', { name: /Chuyển/ }));

    expect(await screen.findByText(/Đơn vị cha không hợp lệ/)).toBeInTheDocument();
    expect(screen.queryByText('Đã chuyển đơn vị "Kế toán"')).not.toBeInTheDocument();
  });

  it('adds a sub-unit from the plus button on a row', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    server.use(...backend.handlers);
    const user = userEvent.setup();
    renderTree();

    await screen.findByText('Kinh doanh (KD)', {}, FIRST_LOAD);
    await user.click(screen.getByRole('button', { name: 'Thêm đơn vị con của "Kinh doanh"' }));
    const dialog = await dialogWith('Thêm đơn vị dưới "Kinh doanh"');
    await user.type(within(dialog).getByLabelText('Tên đơn vị'), 'Tổ Miền Bắc');
    await user.type(within(dialog).getByLabelText('Mã đơn vị'), 'KD-MB');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText('Đã thêm đơn vị "Tổ Miền Bắc"')).toBeInTheDocument();
    expect(backend.units.find((u) => u.code === 'KD-MB')?.parentId).toBe('unit-KD');
  });

  it('opens the add dialog from the plus button with the keyboard', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    server.use(...backend.handlers);
    const user = userEvent.setup();
    renderTree();

    await screen.findByText('Kinh doanh (KD)', {}, FIRST_LOAD);
    screen.getByRole('button', { name: 'Thêm đơn vị con của "Kinh doanh"' }).focus();
    await user.keyboard('{ArrowDown}');
    await user.keyboard(' ');

    expect(await dialogWith('Thêm đơn vị dưới "Kinh doanh"')).toBeInTheDocument();
  });

  it('asks nothing and sends nothing for a drop into a sub-unit', async () => {
    const backend = orgBackend();
    withDepartments(backend);
    let moves = 0;
    server.use(
      http.post(`${api}/units/:id/move`, () => {
        moves += 1;
        return HttpResponse.json(backend.units[0]);
      }),
      ...backend.handlers,
    );
    renderTree();

    await screen.findByText('Kinh doanh (KD)', {}, FIRST_LOAD);
    dragOnto('Hà Nội (HN)', 'Kinh doanh (KD)');
    // a valid drop right after: its question is the only one, so the refused drop asked nothing
    dragOnto('Kế toán (KT)', 'Kinh doanh (KD)');

    expect(await dialogWith('Chuyển "Kế toán" vào "Kinh doanh"?')).toBeInTheDocument();
    expect(screen.getAllByRole('dialog')).toHaveLength(1);
    expect(moves).toBe(0);
  });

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

  it('sets the unit head', async () => {
    let sent: UnitRequest | undefined;
    let searched: string | null = null;
    server.use(
      ...orgBackend().handlers,
      http.get(`${api}/employees`, ({ request }) => {
        const query = new URL(request.url).searchParams;
        searched = query.get('companyId');
        expect(query.get('status')).toBe('ACTIVE');
        return HttpResponse.json({
          content: [
            {
              id: 'emp-1',
              code: 'PIG00001',
              fullName: 'Trần Văn Trưởng',
              companyId: COMPANY_ID,
              unitId: HANOI_ID,
              jobTitle: 'Giám đốc chi nhánh',
              email: 'truong@example.com',
              phone: '0912345678',
              hireDate: '2020-01-01',
              status: 'ACTIVE',
            },
          ],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        });
      }),
      http.put(`${api}/units/:id`, async ({ request }) => {
        sent = (await request.json()) as UnitRequest;
        return HttpResponse.json({ ...sent, id: HANOI_ID, companyId: COMPANY_ID, version: 1 });
      }),
    );
    const user = userEvent.setup();
    renderTree();

    await user.click(await screen.findByText('Hà Nội (HN)', undefined, FIRST_LOAD));
    await user.click(screen.getByRole('button', { name: 'Sửa' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByLabelText('Trưởng đơn vị'));
    await user.click(await screen.findByText('Trần Văn Trưởng (PIG00001)'));
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    await waitFor(() => {
      expect(sent?.headEmployeeId).toBe('emp-1');
    });
    expect(searched).toBe(COMPANY_ID);
  });
});

describe('CompaniesPage', () => {
  it('creates a company', async () => {
    const backend = orgBackend();
    server.use(...backend.handlers);
    const user = userEvent.setup();
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const router = createMemoryRouter(routes, { initialEntries: ['/companies'] });
    render(
      <AppProviders queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>,
    );

    expect(
      await within(await screen.findByRole('main', {}, { timeout: 10_000 })).findByText(
        'Công ty PIG',
      ),
    ).toBeInTheDocument();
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
    renderAt('/companies');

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
    renderAt('/companies');

    await user.click(await screen.findByRole('button', { name: 'Thêm công ty' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Mã công ty'), 'HN2');
    await user.type(within(dialog).getByLabelText('Tên công ty'), 'Công ty Hà Nội 2');
    await user.type(within(dialog).getByLabelText('Tiền tố mã nhân viên'), 'hn');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(
      await within(dialog).findByText('Không lưu được. Vui lòng thử lại.'),
    ).toBeInTheDocument();
    expect(within(screen.getByRole('main')).getByText('Công ty PIG')).toBeInTheDocument();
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
    renderAt('/companies');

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
    renderAt('/companies');

    expect(await screen.findByText('Không tải được dữ liệu.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Thử lại' }));

    expect(
      await within(await screen.findByRole('main', {}, { timeout: 10_000 })).findByText(
        'Công ty PIG',
      ),
    ).toBeInTheDocument();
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

  it('a drop between two units makes a sibling', () => {
    const c = units[2];
    if (!c) throw new Error('fixture');
    // next to "c" = under c's parent "b"; onto "c" = under "c"
    expect(dropParent(units, 'd', c, false)).toBe('b');
    expect(dropParent(units, 'd', c, true)).toBe('c');
  });

  it('refuses a drop into the unit itself or its sub-units', () => {
    const [a, b, c, d] = units;
    if (!a || !b || !c || !d) throw new Error('fixture');
    expect(dropParent(units, 'a', c, true)).toBeUndefined();
    expect(dropParent(units, 'b', b, true)).toBeUndefined();
    // already there: nothing to move
    expect(dropParent(units, 'b', a, true)).toBeUndefined();
    // next to a top-level unit = top level
    expect(dropParent(units, 'b', d, false)).toBeNull();
  });

  it('decides the drop zone by the pointer height only', () => {
    const row = { top: 100, height: 40 };
    expect(dropZone(105, row)).toBe('before');
    expect(dropZone(109, row)).toBe('before');
    expect(dropZone(110, row)).toBe('inside');
    expect(dropZone(120, row)).toBe('inside');
    expect(dropZone(130, row)).toBe('inside');
    expect(dropZone(131, row)).toBe('after');
    expect(dropZone(135, row)).toBe('after');
    expect(dropZone(0, { top: 0, height: 0 })).toBe('inside');
  });

  it('builds the tree and finds a subtree', () => {
    const tree = buildTree(units);

    expect(tree.map((n) => n.unit.id)).toEqual(['a', 'd']);
    expect(tree[0]?.children[0]?.children[0]?.unit.id).toBe('c');
    expect([...subtreeIds(units, 'b')].sort()).toEqual(['b', 'c']);
  });
});
