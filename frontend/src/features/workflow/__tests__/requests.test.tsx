import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { http, HttpResponse, type HttpHandler } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { RequestDetail, RequestSummary, SubmitRequestBody } from '../api/useRequests';
import type { RequestType } from '../api/useRequestTypes';
import { pickDate, pickRange } from '../../../shared/ui/__tests__/pickers.spec';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const ACCOUNT_ID = '0190f0d6-0000-7000-8000-0000000000a1';
const FLOW_TIMEOUT = 20_000;
const FIRST_LOAD = { timeout: 10_000 };

function systemType(
  id: string,
  templateCode: RequestType['templateCode'],
  name: string,
): RequestType {
  return { ...annualLeaveType(), id, templateCode, name, fields: [] };
}

function annualLeaveType(): RequestType {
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
      {
        id: 'f-handover',
        label: 'Ngày bàn giao',
        type: 'DATE',
        required: false,
        options: [],
        system: false,
      },
      {
        id: 'f-note',
        label: 'Ghi chú',
        type: 'TEXT',
        required: false,
        options: [],
        system: false,
      },
    ],
    steps: [{ approverKind: 'DIRECT_MANAGER', approverEmployeeId: null, condition: null }],
    version: 0,
  };
}

function sampleRequest(overrides: Partial<RequestDetail> = {}): RequestDetail {
  return {
    id: 'r-1',
    companyId: COMPANY_ID,
    requestTypeId: 't-annual',
    typeName: 'Nghỉ phép năm',
    templateCode: 'ANNUAL_LEAVE',
    submitterEmployeeId: 'e-1',
    submitterAccountId: ACCOUNT_ID,
    submitterName: 'Nguyễn Nhân Viên',
    status: 'PENDING',
    currentStep: 1,
    fromDate: '2026-03-02',
    toDate: '2026-03-03',
    days: 2,
    submittedAt: '2026-03-01T08:00:00Z',
    decidedAt: null,
    version: 0,
    submitterRemainingLeave: 8,
    values: [
      {
        fieldId: 'f-period',
        label: 'Từ ngày – đến ngày',
        type: 'DATE_RANGE',
        value: '2026-03-02/2026-03-03',
      },
      { fieldId: 'f-days', label: 'Số ngày nghỉ', type: 'NUMBER', value: '2' },
    ],
    steps: [
      {
        position: 1,
        kind: 'DIRECT_MANAGER',
        state: 'PENDING',
        note: 'NONE',
        companyHr: false,
        approvers: [{ accountId: ACCOUNT_ID, employeeId: 'e-mgr', name: 'Lê Quản Lý' }],
        decidedByAccountId: null,
        decidedByName: null,
        decidedAt: null,
        reason: null,
      },
    ],
    ...overrides,
  };
}

function toSummary(detail: RequestDetail): RequestSummary {
  return {
    id: detail.id,
    requestTypeId: detail.requestTypeId,
    typeName: detail.typeName,
    templateCode: detail.templateCode,
    submitterEmployeeId: detail.submitterEmployeeId,
    submitterName: detail.submitterName,
    status: detail.status,
    currentStep: detail.currentStep ?? null,
    totalSteps: detail.steps.length,
    fromDate: detail.fromDate ?? null,
    toDate: detail.toDate ?? null,
    days: detail.days ?? null,
    submittedAt: detail.submittedAt,
    decidedAt: detail.decidedAt ?? null,
    version: detail.version,
    submitterRemainingLeave: detail.submitterRemainingLeave ?? null,
    quotaSeq: detail.quotaSeq ?? null,
    quotaLimit: detail.quotaLimit ?? null,
  };
}

function requestBackend(permissions: string[], initial?: RequestDetail[]) {
  const store = new Map<string, RequestDetail>((initial ?? []).map((r) => [r.id, r]));
  let submitted: SubmitRequestBody | null = null;
  let approvedId: string | null = null;
  let approveCount = 0;
  let rejectedBody: { id: string; reason: string } | null = null;
  let cancelledId: string | null = null;
  let revokedBody: { id: string; reason: string } | null = null;
  let submitOverBalance = false;

  const handlers: HttpHandler[] = [
    http.get(`${api}/auth/csrf`, () => HttpResponse.json({ token: 'csrf' })),
    http.get(`${api}/companies`, () =>
      HttpResponse.json([
        { id: COMPANY_ID, code: 'PIG', name: 'Pig', status: 'ACTIVE', employeeCodePrefix: 'PIG' },
      ]),
    ),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: ACCOUNT_ID,
        email: 'nv@example.com',
        systemAdmin: false,
        companies: [{ companyId: COMPANY_ID, code: 'PIG', name: 'Pig', permissions }],
      }),
    ),
    http.get(`${api}/companies/${COMPANY_ID}/request-types`, () =>
      HttpResponse.json([
        annualLeaveType(),
        systemType('t-advance', 'ADVANCE_PURCHASE', 'Tạm ứng mua sắm'),
        systemType('t-room', 'MEETING_ROOM_BOOKING', 'Đặt phòng họp'),
      ]),
    ),
    http.post(`${api}/companies/${COMPANY_ID}/requests`, async ({ request }) => {
      submitted = (await request.json()) as SubmitRequestBody;
      if (submitOverBalance) {
        return HttpResponse.json(
          { code: 'WORKFLOW_LEAVE_EXCEEDED', remaining: 1, title: 'Còn 1 ngày phép' },
          { status: 422 },
        );
      }
      const created = sampleRequest({ id: 'r-new' });
      store.set(created.id, created);
      return HttpResponse.json(created, { status: 201 });
    }),
    http.get(`${api}/companies/${COMPANY_ID}/requests/mine`, ({ request }) => {
      const status = new URL(request.url).searchParams.get('status');
      const items = [...store.values()]
        .filter((r) => !status || r.status === status)
        .map(toSummary);
      return HttpResponse.json({
        content: items,
        page: 0,
        size: 20,
        totalElements: items.length,
        totalPages: 1,
      });
    }),
    http.get(`${api}/companies/${COMPANY_ID}/requests/pending-approval`, () => {
      const items = [...store.values()]
        .filter((r) => r.status === 'PENDING' || r.status === 'IN_REVIEW')
        .map(toSummary);
      return HttpResponse.json({
        content: items,
        page: 0,
        size: 20,
        totalElements: items.length,
        totalPages: 1,
      });
    }),
    http.get(`${api}/requests/:id`, ({ params }) => {
      const found = store.get(String(params.id));
      return found ? HttpResponse.json(found) : new HttpResponse(null, { status: 404 });
    }),
    http.post(`${api}/requests/:id/cancel`, ({ params }) => {
      const id = String(params.id);
      cancelledId = id;
      const cur = store.get(id);
      if (!cur) {
        return new HttpResponse(null, { status: 404 });
      }
      const next: RequestDetail = { ...cur, status: 'CANCELLED', currentStep: null };
      store.set(id, next);
      return HttpResponse.json(next);
    }),
    http.post(`${api}/requests/:id/approve`, ({ params }) => {
      const id = String(params.id);
      approvedId = id;
      approveCount += 1;
      const cur = store.get(id);
      if (!cur) {
        return new HttpResponse(null, { status: 404 });
      }
      const next: RequestDetail = { ...cur, status: 'APPROVED', currentStep: null };
      store.set(id, next);
      return HttpResponse.json(next);
    }),
    http.post(`${api}/requests/:id/revoke`, async ({ params, request }) => {
      const id = String(params.id);
      const body = (await request.json()) as { reason: string };
      revokedBody = { id, reason: body.reason };
      const cur = store.get(id);
      if (!cur) {
        return new HttpResponse(null, { status: 404 });
      }
      const next: RequestDetail = {
        ...cur,
        status: 'REVOKED',
        revokeReason: body.reason,
        revokedByName: 'Trần HR',
      };
      store.set(id, next);
      return HttpResponse.json(next);
    }),
    http.post(`${api}/requests/:id/reject`, async ({ params, request }) => {
      const id = String(params.id);
      const body = (await request.json()) as { reason: string };
      rejectedBody = { id, reason: body.reason };
      const cur = store.get(id);
      if (!cur) {
        return new HttpResponse(null, { status: 404 });
      }
      const next: RequestDetail = { ...cur, status: 'REJECTED', currentStep: null };
      store.set(id, next);
      return HttpResponse.json(next);
    }),
  ];

  return {
    handlers,
    setOverBalance: (v: boolean) => {
      submitOverBalance = v;
    },
    get submitted() {
      return submitted;
    },
    get approvedId() {
      return approvedId;
    },
    get approveCount() {
      return approveCount;
    },
    get rejectedBody() {
      return rejectedBody;
    },
    get cancelledId() {
      return cancelledId;
    },
    get revokedBody() {
      return revokedBody;
    },
  };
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

function renderAt(path: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  return render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

async function choose(user: UserEvent, label: string, option: string) {
  const box = await screen.findByRole('combobox', { name: label });
  await user.click(box);
  const options = await screen.findAllByTitle(option);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${option}`);
  }
  await user.click(last);
}

describe('workflow requests', () => {
  it(
    'hides system-only request types from the new request form',
    async () => {
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:CREATE']);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/requests/new');

      await screen.findByRole('heading', { name: 'Tạo đơn' }, FIRST_LOAD);
      await user.click(await screen.findByRole('combobox', { name: 'Loại đơn' }));
      expect((await screen.findAllByTitle('Nghỉ phép năm')).length).toBeGreaterThan(0);
      expect(screen.queryByTitle('Tạm ứng mua sắm')).not.toBeInTheDocument();
      expect(screen.queryByTitle('Đặt phòng họp')).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'creates a request from the type fields',
    async () => {
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:CREATE']);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/requests/new');

      await screen.findByRole('heading', { name: 'Tạo đơn' }, FIRST_LOAD);
      await choose(user, 'Loại đơn', 'Nghỉ phép năm');
      await pickRange(user, 'Từ ngày – đến ngày', '02/03/2026', '03/03/2026');
      await pickDate(user, 'Ngày bàn giao', '01/03/2026');
      await user.type(screen.getByLabelText('Số ngày nghỉ'), '2');
      await user.click(await screen.findByRole('textbox', { name: 'Ghi chú' }));
      await user.keyboard('Bàn giao cho chị Lan');
      await user.click(screen.getByRole('button', { name: 'Gửi đơn' }));

      expect(await screen.findByText('Đã gửi đơn')).toBeInTheDocument();
      expect(backend.submitted).toEqual({
        requestTypeId: 't-annual',
        values: {
          'f-period': '2026-03-02/2026-03-03',
          'f-days': '2',
          'f-handover': '2026-03-01',
          'f-note': '<p>Bàn giao cho chị Lan</p>',
        },
      });
      expect(await screen.findByText('Tiến trình phê duyệt', {}, FIRST_LOAD)).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows the remaining leave when over balance',
    async () => {
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:CREATE']);
      backend.setOverBalance(true);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/requests/new');

      await screen.findByRole('heading', { name: 'Tạo đơn' }, FIRST_LOAD);
      await choose(user, 'Loại đơn', 'Nghỉ phép năm');
      await pickRange(user, 'Từ ngày – đến ngày', '02/03/2026', '03/03/2026');
      await user.type(screen.getByLabelText('Số ngày nghỉ'), '2');
      await user.click(screen.getByRole('button', { name: 'Gửi đơn' }));

      expect(await screen.findByText('Còn 1 ngày phép')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'lists my requests and cancels',
    async () => {
      const backend = requestBackend(
        ['REQUESTS:VIEW', 'REQUESTS:CREATE'],
        [sampleRequest({ id: 'r-open' })],
      );
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/requests');

      await screen.findByText('Nghỉ phép năm', {}, FIRST_LOAD);
      await user.click(screen.getByRole('button', { name: 'Huỷ đơn' }));
      const dialog = await screen.findByRole('dialog');
      await user.click(within(dialog).getByRole('button', { name: 'Huỷ đơn' }));

      await waitFor(() => {
        expect(backend.cancelledId).toBe('r-open');
      });
      expect(await screen.findByText('Đã huỷ')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'shows the approval timeline',
    async () => {
      const inReview = sampleRequest({
        id: 'r-tl',
        status: 'IN_REVIEW',
        currentStep: 2,
        steps: [
          {
            position: 1,
            kind: 'DIRECT_MANAGER',
            state: 'APPROVED',
            note: 'NONE',
            companyHr: false,
            approvers: [{ accountId: 'a-1', employeeId: 'e-1', name: 'Lê Quản Lý' }],
            decidedByAccountId: 'a-1',
            decidedByName: 'Lê Quản Lý',
            decidedAt: '2026-03-01T09:00:00Z',
            reason: null,
          },
          {
            position: 2,
            kind: 'COMPANY_HR',
            state: 'PENDING',
            note: 'NONE',
            companyHr: true,
            approvers: [{ accountId: ACCOUNT_ID, employeeId: 'e-hr', name: 'Trần HR' }],
            decidedByAccountId: null,
            decidedByName: null,
            decidedAt: null,
            reason: null,
          },
        ],
      });
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:APPROVE'], [inReview]);
      server.use(...backend.handlers);
      renderAt('/requests/r-tl');

      expect(
        await screen.findByText('Đã gửi đơn · Nguyễn Nhân Viên', {}, FIRST_LOAD),
      ).toBeInTheDocument();
      expect(screen.getByText('Bước 1 · Quản lý trực tiếp')).toBeInTheDocument();
      expect(screen.getByText('Đã duyệt')).toBeInTheDocument();
      expect(screen.getByText('Bước 2 · HR công ty')).toBeInTheDocument();
      expect(screen.getByText('Đang chờ')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'approves and rejects with a reason',
    async () => {
      const r1 = sampleRequest({ id: 'r-1' });
      const r2 = sampleRequest({ id: 'r-2', submitterName: 'Phạm Nhân Viên' });
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:APPROVE'], [r1, r2]);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/requests/pending-approval');

      await screen.findByText('Nguyễn Nhân Viên', {}, FIRST_LOAD);
      const row1 = screen.getByText('Nguyễn Nhân Viên').closest('tr');
      if (!row1) {
        throw new Error('missing row 1');
      }
      await user.dblClick(within(row1).getByRole('button', { name: 'Duyệt' }));
      await waitFor(() => {
        expect(backend.approvedId).toBe('r-1');
      });
      expect(backend.approveCount).toBe(1);

      const row2 = screen.getByText('Phạm Nhân Viên').closest('tr');
      if (!row2) {
        throw new Error('missing row 2');
      }
      await user.click(within(row2).getByRole('button', { name: 'Từ chối' }));
      const modal = await screen.findByRole('dialog');
      await user.click(within(modal).getByRole('button', { name: 'Từ chối' }));
      expect(await within(modal).findByText('Vui lòng nhập lý do từ chối')).toBeInTheDocument();

      await user.type(within(modal).getByLabelText('Lý do từ chối'), 'Trùng lịch trực');
      await user.click(within(modal).getByRole('button', { name: 'Từ chối' }));
      await waitFor(() => {
        expect(backend.rejectedBody).toEqual({ id: 'r-2', reason: 'Trùng lịch trực' });
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'hides approvals menu without approve right',
    async () => {
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:CREATE'], []);
      server.use(...backend.handlers);
      renderAt('/requests');

      const nav = await screen.findByRole('navigation', { name: 'Menu chính' }, FIRST_LOAD);
      await waitFor(() => {
        expect(within(nav).getByText('Đơn của tôi')).toBeInTheDocument();
      });
      expect(within(nav).queryByText('Chờ tôi duyệt')).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'tags a request over the monthly quota for the approver (TASK-036 AC16)',
    async () => {
      const over = sampleRequest({ id: 'r-9', quotaSeq: 4, quotaLimit: 3 });
      const within = sampleRequest({
        id: 'r-8',
        submitterName: 'Phạm B',
        quotaSeq: 2,
        quotaLimit: 3,
      });
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:APPROVE'], [over, within]);
      server.use(...backend.handlers);
      renderAt('/requests/pending-approval');

      expect(await screen.findByText('Vượt hạn mức (4/3)', {}, FIRST_LOAD)).toBeInTheDocument();
      expect(screen.queryByText('Vượt hạn mức (2/3)')).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'lets HR revoke an approved request with a reason (TASK-036 AC36)',
    async () => {
      const approved = sampleRequest({ id: 'r-5', status: 'APPROVED', currentStep: null });
      const backend = requestBackend(['REQUESTS:VIEW', 'TIMESHEETS:UPDATE'], [approved]);
      server.use(...backend.handlers);
      const user = userEvent.setup();
      renderAt('/requests/r-5');

      await user.click(await screen.findByRole('button', { name: 'Thu hồi đơn' }, FIRST_LOAD));
      const modal = await screen.findByRole('dialog');
      await user.click(within(modal).getByRole('button', { name: 'Thu hồi đơn' }));
      expect(await within(modal).findByText('Vui lòng nhập lý do thu hồi')).toBeInTheDocument();
      await user.type(within(modal).getByLabelText('Lý do thu hồi'), 'Nhân viên vẫn đi làm');
      await user.click(within(modal).getByRole('button', { name: 'Thu hồi đơn' }));

      await waitFor(() => {
        expect(backend.revokedBody).toEqual({ id: 'r-5', reason: 'Nhân viên vẫn đi làm' });
      });
      expect(await screen.findByText('Đã thu hồi')).toBeInTheDocument();
      expect(screen.getByText('Trần HR: Nhân viên vẫn đi làm')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'hides revoke without the timesheet right',
    async () => {
      const approved = sampleRequest({ id: 'r-6', status: 'APPROVED', currentStep: null });
      const backend = requestBackend(['REQUESTS:VIEW', 'REQUESTS:APPROVE'], [approved]);
      server.use(...backend.handlers);
      renderAt('/requests/r-6');

      expect(await screen.findByText('Đã duyệt', {}, FIRST_LOAD)).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Thu hồi đơn' })).not.toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});
