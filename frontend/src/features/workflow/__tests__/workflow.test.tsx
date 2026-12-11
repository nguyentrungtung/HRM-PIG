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
  RequestType,
  RequestTypeRequest,
  RoutePreview,
  RoutePreviewRequest,
} from '../api/useRequestTypes';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const CONFIGURE = [
  'REQUEST_TYPES:VIEW',
  'REQUEST_TYPES:CREATE',
  'REQUEST_TYPES:UPDATE',
  'REQUEST_TYPES:DELETE',
];
// a whole UI flow (many renders + typing) outruns vitest's 5 s default on the CI runner with coverage
const FLOW_TIMEOUT = 20_000;
// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
const FIRST_LOAD = { timeout: 10_000 };

function annualLeave(): RequestType {
  return {
    id: 't-annual',
    companyId: COMPANY_ID,
    templateCode: 'ANNUAL_LEAVE',
    name: 'Nghỉ phép năm',
    description: null,
    status: 'ACTIVE',
    fields: [
      {
        id: 'f-period',
        label: 'Từ ngày – đến ngày',
        type: 'DATE_RANGE',
        required: true,
        options: [],
        system: true,
      },
      {
        id: 'f-days',
        label: 'Số ngày nghỉ',
        type: 'NUMBER',
        required: true,
        options: [],
        system: true,
      },
    ],
    steps: [{ approverKind: 'DIRECT_MANAGER', approverEmployeeId: null, condition: null }],
    version: 0,
  };
}

function device(): RequestType {
  return {
    id: 't-device',
    companyId: COMPANY_ID,
    templateCode: null,
    name: 'Cấp thiết bị',
    description: null,
    status: 'INACTIVE',
    fields: [],
    steps: [{ approverKind: 'COMPANY_HR', approverEmployeeId: null, condition: null }],
    version: 0,
  };
}

const PREVIEW: RoutePreview = {
  steps: [
    {
      position: 1,
      approverKind: 'DIRECT_MANAGER',
      outcome: 'ASSIGNED',
      note: 'NONE',
      companyHr: false,
      approvers: [{ accountId: 'a-lead', employeeId: 'e-lead', name: 'Phạm Quản Lý' }],
    },
    {
      position: 2,
      approverKind: 'PARENT_UNIT_HEAD',
      outcome: 'ASSIGNED',
      note: 'NONE',
      companyHr: false,
      approvers: [{ accountId: 'a-boss', employeeId: 'e-boss', name: 'Trần Giám Đốc' }],
    },
  ],
};

interface Backend {
  handlers: HttpHandler[];
  types: RequestType[];
  created?: RequestTypeRequest;
  updated?: RequestTypeRequest;
  previewed?: RoutePreviewRequest;
  activations: number;
}

function workflowBackend(permissions: string[]): Backend {
  const backend: Backend = { handlers: [], types: [annualLeave(), device()], activations: 0 };
  const find = (id: unknown): RequestType | undefined => backend.types.find((t) => t.id === id);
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
    http.get(`${api}/companies/:companyId/request-types`, () => HttpResponse.json(backend.types)),
    http.post(`${api}/companies/:companyId/request-types`, async ({ request }) => {
      const body = (await request.json()) as RequestTypeRequest;
      backend.created = body;
      const created: RequestType = {
        ...device(),
        id: 't-new',
        name: body.name,
        steps: [],
      };
      backend.types.push(created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.get(`${api}/request-types/:id`, ({ params }) => HttpResponse.json(find(params.id))),
    http.put(`${api}/request-types/:id`, async ({ params, request }) => {
      const body = (await request.json()) as RequestTypeRequest;
      backend.updated = body;
      const type = find(params.id);
      if (!type) {
        return new HttpResponse(null, { status: 404 });
      }
      type.steps = body.steps;
      type.version += 1;
      return HttpResponse.json(type);
    }),
    http.post(`${api}/request-types/:id/activate`, ({ params }) => {
      backend.activations += 1;
      const type = find(params.id);
      if (type) {
        type.status = 'ACTIVE';
      }
      return HttpResponse.json(type);
    }),
    http.post(`${api}/request-types/:id/route-preview`, async ({ request }) => {
      backend.previewed = (await request.json()) as RoutePreviewRequest;
      return HttpResponse.json(PREVIEW);
    }),
    http.get(`${api}/employees`, () =>
      HttpResponse.json({
        content: [
          {
            id: 'e-sender',
            code: 'PIG00002',
            fullName: 'Ngô Văn Gửi',
            companyId: COMPANY_ID,
            unitId: 'u-1',
            jobTitle: 'Nhân viên',
            email: 'gui@congty.vn',
            phone: '0912345678',
            hireDate: '2024-01-02',
            status: 'ACTIVE',
          },
        ],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      }),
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

/** Picks `option` in the select labelled `label` (the `nth` one when several steps share the label). */
async function choose(user: UserEvent, label: string, option: string, nth = 0): Promise<void> {
  const box = screen.getAllByRole('combobox', { name: label }).at(nth);
  if (!box) {
    throw new Error(`no select ${label}`);
  }
  await user.click(box);
  const options = await screen.findAllByTitle(option);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${option}`);
  }
  await user.click(last);
}

function rowOf(text: string): HTMLElement {
  const row = screen.getByText(text).closest('tr');
  if (!row) {
    throw new Error(`no row ${text}`);
  }
  return row;
}

describe('request types (TASK-026)', () => {
  it(
    'lists templates and activates a new type',
    async () => {
      const backend = workflowBackend(CONFIGURE);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/request-types');

      await screen.findByText('Nghỉ phép năm', {}, FIRST_LOAD);
      expect(within(rowOf('Nghỉ phép năm')).getByText('Mẫu')).toBeInTheDocument();
      // a template can only be deactivated (BR-09)
      expect(
        within(rowOf('Nghỉ phép năm')).queryByRole('button', { name: 'Xoá' }),
      ).not.toBeInTheDocument();
      expect(within(rowOf('Cấp thiết bị')).queryByText('Mẫu')).not.toBeInTheDocument();

      await user.click(within(rowOf('Cấp thiết bị')).getByRole('button', { name: 'Đưa vào dùng' }));
      expect(await screen.findByText('Đã đưa "Cấp thiết bị" vào dùng')).toBeInTheDocument();
      expect(backend.activations).toBe(1);

      await user.click(screen.getByRole('button', { name: 'Thêm loại đơn' }));
      const dialog = await screen.findByRole('dialog');
      await user.type(within(dialog).getByLabelText('Tên loại đơn'), 'Công tác phí');
      await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Đã thêm loại đơn "Công tác phí"')).toBeInTheDocument();
      expect(backend.created).toEqual({
        name: 'Công tác phí',
        description: null,
        fields: [],
        steps: [],
      });
      expect(await screen.findByRole('heading', { name: 'Công tác phí' })).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'edits route and previews approvers',
    async () => {
      const backend = workflowBackend(CONFIGURE);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/request-types/t-annual');

      await screen.findByRole('heading', { name: 'Nghỉ phép năm' }, FIRST_LOAD);
      // system fields of a template are locked (AC12)
      expect(screen.getAllByLabelText('Tên trường')[1]).toBeDisabled();

      await user.click(screen.getByRole('tab', { name: 'Luồng phê duyệt' }));
      await user.click(screen.getByRole('button', { name: 'Thêm bước' }));
      await choose(user, 'Người duyệt', 'Trưởng đơn vị cấp trên', 1);
      await choose(user, 'Chỉ áp dụng khi trường', 'Số ngày nghỉ', 1);
      await choose(user, 'So sánh', '>');
      await user.type(screen.getByLabelText('Giá trị'), '3');
      await user.click(screen.getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Đã lưu loại đơn "Nghỉ phép năm"')).toBeInTheDocument();
      expect(backend.updated?.version).toBe(0);
      expect(backend.updated?.steps).toEqual([
        { approverKind: 'DIRECT_MANAGER', approverEmployeeId: null, condition: null },
        {
          approverKind: 'PARENT_UNIT_HEAD',
          approverEmployeeId: null,
          condition: { fieldId: 'f-days', operator: 'GT', value: '3' },
        },
      ]);

      await user.click(screen.getByRole('tab', { name: 'Xem trước luồng' }));
      await choose(user, 'Nhân viên gửi đơn', 'Ngô Văn Gửi (PIG00002)');
      await user.type(screen.getByLabelText('Số ngày nghỉ'), '5');
      await user.click(screen.getByRole('button', { name: 'Xem trước' }));

      const result = await screen.findByRole('list', { name: 'Người duyệt từng bước' });
      expect(backend.previewed).toEqual({ employeeId: 'e-sender', values: { 'f-days': '5' } });
      expect(within(result).getByText('Bước 2 · Trưởng đơn vị cấp trên')).toBeInTheDocument();
      expect(within(result).getByText('Phạm Quản Lý')).toBeInTheDocument();
      expect(within(result).getByText('Trần Giám Đốc')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('hides menu without request type right', async () => {
    server.use(...workflowBackend(['REQUESTS:CREATE']).handlers);
    renderAt('/');

    const nav = await screen.findByRole('navigation', { name: 'Menu chính' }, FIRST_LOAD);
    await waitFor(() => {
      expect(within(nav).getByRole('menuitem', { name: /Cá nhân/ })).toBeInTheDocument();
    });
    expect(within(nav).queryByRole('menuitem', { name: /Đơn từ/ })).not.toBeInTheDocument();
    expect(within(nav).queryByText('Loại đơn')).not.toBeInTheDocument();
  });
});
