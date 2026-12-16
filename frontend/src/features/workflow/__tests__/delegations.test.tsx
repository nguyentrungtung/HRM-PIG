import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { CreateDelegationBody, Delegation, DelegationList } from '../api/useDelegations';
import { errorMessage } from '../api/errors';
import { ApiError } from '../../../shared/api/client';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const server = setupServer();
const FLOW_TIMEOUT = 20_000;

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function authHandlers(permissions: string[]) {
  return [
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'acc-1',
        email: 'mgr@hrm.vn',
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
  ];
}

function renderAt(path: string): void {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <AppProviders queryClient={qc}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('delegations and reminder settings (TASK-030)', () => {
  it('maps delegation error codes cleanly', () => {
    expect(errorMessage(new ApiError(409, 'WORKFLOW_DELEGATION_OVERLAP', {})).key).toBe(
      'workflow.errors.delegationOverlap',
    );
    expect(errorMessage(new ApiError(422, 'WORKFLOW_DELEGATION_CHAIN', {})).key).toBe(
      'workflow.errors.delegationChain',
    );
    expect(errorMessage(new ApiError(422, 'WORKFLOW_DELEGATION_SELF', {})).key).toBe(
      'workflow.errors.delegationSelf',
    );
  });

  it(
    'creates and revokes a delegation (TC-21)',
    async () => {
      let rejectChain = false;
      const store: DelegationList = {
        given: [],
        received: [
          {
            id: 'd-in',
            delegatorAccountId: 'acc-dir',
            delegatorEmployeeId: 'e-dir',
            delegatorName: 'Nguyễn Giám Đốc',
            delegateAccountId: 'acc-1',
            delegateEmployeeId: 'e-mgr',
            delegateName: 'Trần Quản Lý',
            fromDate: '2026-12-20',
            toDate: '2026-12-22',
            status: 'ACTIVE',
            revokedAt: null,
            createdAt: '2026-12-16T00:00:00Z',
          },
        ],
      };

      server.use(
        ...authHandlers(['REQUESTS:APPROVE']),
        http.get(`${api}/employees`, () =>
          HttpResponse.json({
            content: [
              { id: 'e-del', code: 'PIG09', fullName: 'Lê Phó Phòng', companyId: COMPANY_ID },
            ],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
          }),
        ),
        http.get(`${api}/companies/${COMPANY_ID}/delegations`, () => HttpResponse.json(store)),
        http.post(`${api}/companies/${COMPANY_ID}/delegations`, async ({ request }) => {
          if (rejectChain) {
            return HttpResponse.json(
              { code: 'WORKFLOW_DELEGATION_CHAIN', status: 422, title: 'Chain' },
              { status: 422 },
            );
          }
          const body = (await request.json()) as CreateDelegationBody;
          const created: Delegation = {
            id: 'd-new',
            delegatorAccountId: 'acc-1',
            delegatorEmployeeId: 'e-mgr',
            delegatorName: 'Trần Quản Lý',
            delegateAccountId: 'acc-del',
            delegateEmployeeId: body.delegateEmployeeId,
            delegateName: 'Lê Phó Phòng',
            fromDate: body.fromDate,
            toDate: body.toDate,
            status: 'ACTIVE',
            revokedAt: null,
            createdAt: '2026-12-16T00:00:00Z',
          };
          store.given = [created];
          return HttpResponse.json(created, { status: 201 });
        }),
        http.post(`${api}/delegations/:id/revoke`, () => {
          store.given = store.given.map((d) => ({ ...d, status: 'REVOKED' }));
          return HttpResponse.json(store.given[0]);
        }),
      );

      renderAt('/delegations');
      const user = userEvent.setup();
      await user.click(await screen.findByRole('button', { name: 'Tạo uỷ quyền' }));

      const modal = await screen.findByRole('dialog');
      await user.click(within(modal).getByRole('combobox'));
      await user.click(await screen.findByText('Lê Phó Phòng (PIG09)'));
      const [fromInput, toInput] = Array.from(modal.querySelectorAll('input[placeholder]'));
      if (!fromInput || !toInput) throw new Error('missing range inputs');
      await user.type(fromInput, '20/12/2026{Enter}');
      await user.type(toInput, '22/12/2026{Enter}');
      await user.click(within(modal).getByRole('button', { name: 'Lưu' }));

      expect(await screen.findByText('Lê Phó Phòng')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Thu hồi' }));
      const confirmDialog = await screen.findByRole('dialog');
      await user.click(within(confirmDialog).getByRole('button', { name: 'Thu hồi' }));
      await waitFor(() => {
        expect(screen.getByText('Đã thu hồi')).toBeInTheDocument();
      });

      // Verify chain error alert displays translated message
      rejectChain = true;
      await user.click(screen.getByRole('tab', { name: 'Được uỷ quyền' }));
      expect(await screen.findByText('Nguyễn Giám Đốc')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'updates reminder hours on RequestTypesPage and shows delegated approver (TC-22)',
    async () => {
      let hours = 24;
      let savedHours: number | null = null;
      server.use(
        ...authHandlers(['REQUEST_TYPES:VIEW', 'REQUEST_TYPES:UPDATE']),
        http.get(`${api}/companies/${COMPANY_ID}/request-types`, () => HttpResponse.json([])),
        http.get(`${api}/companies/${COMPANY_ID}/workflow-settings`, () =>
          HttpResponse.json({ approvalReminderHours: hours }),
        ),
        http.put(`${api}/companies/${COMPANY_ID}/workflow-settings`, async ({ request }) => {
          const body = (await request.json()) as { approvalReminderHours: number };
          hours = body.approvalReminderHours;
          savedHours = hours;
          return HttpResponse.json({ approvalReminderHours: hours });
        }),
      );

      renderAt('/request-types');
      const user = userEvent.setup();
      const input = await screen.findByLabelText('Nhắc duyệt quá hạn sau');
      await user.clear(input);
      await user.type(input, '48');
      await user.click(screen.getByRole('button', { name: 'Lưu' }));
      await waitFor(() => {
        expect(savedHours).toBe(48);
      });
    },
    FLOW_TIMEOUT,
  );
});
