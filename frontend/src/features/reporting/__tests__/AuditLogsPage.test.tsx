import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import type { CurrentAccount } from '../../identity';
import { AuditLogsPage } from '../pages/AuditLogsPage';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const EMP_ID = '0190f0d6-0000-7000-8000-0000000000e1';

let me: CurrentAccount = {
  id: '0190f0d6-0000-7000-8000-000000000001',
  email: 'auditor@example.com',
  systemAdmin: false,
  companies: [{ companyId: COMPANY_ID, permissions: ['AUDIT_LOGS:VIEW'] }],
  scope: { wholeGroup: true, companies: {} },
};

const server = setupServer(
  http.get(`${api}/auth/me`, () => HttpResponse.json(me)),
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
  http.get(`${api}/employees`, () =>
    HttpResponse.json({
      content: [
        {
          id: EMP_ID,
          code: 'PIG001',
          fullName: 'Nguyễn Văn X',
          unitId: '0190f0d6-0000-7000-8000-0000000000u1',
          unitName: 'Phòng IT',
          jobTitle: 'Kỹ sư',
          status: 'ACTIVE',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    }),
  ),
  http.get(`${api}/audit-logs`, () =>
    HttpResponse.json({
      content: [
        {
          id: '0190f0d6-0000-7000-8000-0000000000a1',
          companyId: COMPANY_ID,
          companyName: 'Công ty PIG',
          actorId: '0190f0d6-0000-7000-8000-000000000002',
          actorEmail: 'hr.a@example.com',
          actorDisplay: 'hr.a@example.com',
          action: 'VIEW_SENSITIVE',
          entityType: 'EMPLOYEE',
          entityId: EMP_ID,
          entityLabel: 'PIG001 - Nguyễn Văn X',
          fields: ['NATIONAL_ID'],
          fieldLabels: ['CCCD'],
          occurredAt: '2027-03-05T02:00:00Z',
          occurredAtDisplay: '05/03/2027 09:00:00',
          ipAddress: '203.0.113.10',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    }),
  ),
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  me = {
    id: '0190f0d6-0000-7000-8000-000000000001',
    email: 'auditor@example.com',
    systemAdmin: false,
    companies: [{ companyId: COMPANY_ID, permissions: ['AUDIT_LOGS:VIEW'] }],
    scope: { wholeGroup: true, companies: {} },
  };
});
afterAll(() => {
  server.close();
});

function renderPage(): void {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  render(
    <AppProviders queryClient={queryClient}>
      <AuditLogsPage />
    </AppProviders>,
  );
}

describe('AuditLogsPage', () => {
  it('rendersFilteredAuditLogsWithIp', async () => {
    renderPage();

    expect(await screen.findByText('hr.a@example.com')).toBeInTheDocument();
    expect(screen.getByText('203.0.113.10')).toBeInTheDocument();
    expect(screen.getByText('PIG001 - Nguyễn Văn X')).toBeInTheDocument();
    expect(screen.getByText('CCCD')).toBeInTheDocument();
    expect(screen.getByText('05/03/2027 09:00:00')).toBeInTheDocument();
  });

  it('hidesOrBlocksWhenUnauthorized', async () => {
    me = {
      id: '0190f0d6-0000-7000-8000-000000000009',
      email: 'hr@example.com',
      systemAdmin: false,
      companies: [{ companyId: COMPANY_ID, permissions: ['REPORTS:VIEW'] }],
      scope: { wholeGroup: false, companies: {} },
    };

    renderPage();

    expect(
      await screen.findByText('Bạn không có quyền truy cập chức năng này'),
    ).toBeInTheDocument();
  });

  it('triggersExcelExport', async () => {
    const user = userEvent.setup();
    let exported = false;
    server.use(
      http.get(`${api}/audit-logs/export`, () => {
        exported = true;
        return new HttpResponse(new Uint8Array([80, 75, 3, 4]), {
          status: 200,
          headers: {
            'Content-Type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
          },
        });
      }),
    );

    renderPage();
    await screen.findByText('hr.a@example.com');

    await user.click(screen.getByRole('button', { name: /Xuất Excel/i }));

    await waitFor(() => {
      expect(exported).toBe(true);
    });
    expect(await screen.findByText('Đã xuất nhật ký truy cập ra tệp Excel')).toBeInTheDocument();
  });

  it('displaysVietnameseFieldLabelsAndSystemActor', async () => {
    const user = userEvent.setup();
    server.use(
      http.get(`${api}/audit-logs`, ({ request }) => {
        const url = new URL(request.url);
        const sys = url.searchParams.get('systemOnly');
        return HttpResponse.json({
          content: [
            {
              id: '0190f0d6-0000-7000-8000-0000000000a2',
              companyId: null,
              companyName: 'Toàn tập đoàn',
              actorId: null,
              actorEmail: 'system',
              actorDisplay: 'Hệ thống (tự động)',
              action: 'UPDATE',
              entityType: 'EMPLOYEE',
              entityId: EMP_ID,
              entityLabel: 'PIG001 - Nguyễn Văn X',
              fields: ['NATIONAL_ID', 'BANK_ACCOUNT'],
              fieldLabels: ['CCCD', 'Số tài khoản'],
              occurredAt: '2027-03-04T19:00:00Z',
              occurredAtDisplay: '05/03/2027 02:00:00',
              ipAddress: '—',
            },
          ],
          page: 0,
          size: 20,
          totalElements: sys === 'true' ? 1 : 1,
          totalPages: 1,
        });
      }),
    );

    renderPage();
    expect(await screen.findByText('Hệ thống (tự động)')).toBeInTheDocument();
    expect(screen.getAllByText('Toàn tập đoàn').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('CCCD, Số tài khoản')).toBeInTheDocument();

    await user.click(screen.getByRole('checkbox', { name: 'Chỉ tác nhân hệ thống' }));
    expect(await screen.findByText('05/03/2027 02:00:00')).toBeInTheDocument();
  });

  it('showsErrorAlertAndExportToastOnFailure', async () => {
    const user = userEvent.setup();
    server.use(
      http.get(`${api}/audit-logs`, () =>
        HttpResponse.json(
          { code: 'REPORTING_DATE_RANGE_TOO_WIDE', detail: 'Range too wide' },
          { status: 422 },
        ),
      ),
      http.get(`${api}/audit-logs/export`, () =>
        HttpResponse.json(
          { code: 'REPORTING_EXPORT_TOO_LARGE', detail: 'Too large' },
          { status: 422 },
        ),
      ),
    );

    renderPage();
    expect(
      await screen.findByText('Khoảng thời gian tra cứu nhật ký không được vượt quá 12 tháng'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Xuất Excel/i }));
    expect(
      await screen.findByText(
        'Kết quả vượt quá 10.000 dòng, vui lòng thu hẹp bộ lọc trước khi xuất Excel',
      ),
    ).toBeInTheDocument();
  });
});
