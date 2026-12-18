import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { AdvanceDetailPage } from '../pages/AdvanceDetailPage';
import { AdvanceListPage } from '../pages/AdvanceListPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const ADVANCE_ID = '00000000-0000-0000-0002-000000000001';
const LINE_ID = '00000000-0000-0000-0003-000000000001';
const RECEIPT_ID = '00000000-0000-0000-0004-000000000001';
const ASSET_TYPE_ID = '00000000-0000-0000-0000-000000000031';
const CREATED_ASSET_ID = '00000000-0000-0000-0005-000000000001';

type Handler = (path: string, url: URL, method: string, init?: RequestInit) => Response | undefined;

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function advanceDetail(extra: Record<string, unknown> = {}): Record<string, unknown> {
  return {
    id: ADVANCE_ID,
    companyId: COMPANY_ID,
    code: 'ADV-2026-0001',
    workflowRequestId: 'wf-1',
    submitterEmployeeId: 'emp-1',
    submitterAccountId: 'acc-1',
    submitterName: 'Nguyễn Văn A',
    category: 'EQUIPMENT',
    purpose: 'Mua bàn phím cơ',
    requestedAmount: 5000000,
    neededDate: '2026-12-20',
    note: null,
    status: 'PENDING_APPROVAL',
    overdue: false,
    rejectionReason: null,
    disbursedAmount: null,
    disbursedDate: null,
    disbursementMethod: null,
    disbursedByName: null,
    disbursementNote: null,
    settlementDueDate: null,
    totalSpent: null,
    differenceAmount: null,
    settlementSubmittedAt: null,
    returnReason: null,
    settledAt: null,
    settledByName: null,
    settlementMethod: null,
    settlementNote: null,
    createdAt: '2026-12-14T09:00:00Z',
    version: 1,
    lines: [],
    steps: [
      {
        position: 1,
        kind: 'DIRECT_MANAGER',
        state: 'PENDING',
        approverNames: ['Quản lý A'],
        decidedByName: null,
        decidedAt: null,
        reason: null,
      },
    ],
    ...extra,
  };
}

function advanceSummary(extra: Record<string, unknown> = {}) {
  return {
    id: ADVANCE_ID,
    companyId: COMPANY_ID,
    code: 'ADV-2026-0001',
    submitterEmployeeId: 'emp-1',
    submitterName: 'Nguyễn Văn A',
    category: 'EQUIPMENT',
    purpose: 'Mua bàn phím cơ',
    requestedAmount: 5000000,
    disbursedAmount: null,
    settlementDueDate: null,
    status: 'PENDING_APPROVAL',
    overdue: false,
    createdAt: '2026-12-14T09:00:00Z',
    version: 1,
    ...extra,
  };
}

function me(permissions: string[]): Response {
  return jsonResponse({
    id: 'acc-1',
    email: 'user@hrm.local',
    systemAdmin: false,
    companies: [{ companyId: COMPANY_ID, permissions }],
    scope: { wholeGroup: false, companies: {} },
  });
}

function requestOf(input: RequestInfo | URL, init?: RequestInit): { url: URL; method: string } {
  if (input instanceof Request) {
    return { url: new URL(input.url), method: init?.method ?? input.method };
  }
  const href = typeof input === 'string' ? input : input.href;
  return { url: new URL(href, window.location.origin), method: init?.method ?? 'GET' };
}

function commonResponse(path: string, permissions: string[]): Response | undefined {
  if (path === '/auth/me') return me(permissions);
  if (path === '/auth/csrf') return new Response(null, { status: 204 });
  if (path === '/companies') {
    return jsonResponse([
      { id: COMPANY_ID, code: 'HRM', name: 'HRM Corp', groupId: 'g1', active: true },
    ]);
  }
  return undefined;
}

function stubFetch(permissions: string[], handler: Handler): void {
  vi.spyOn(globalThis, 'fetch').mockImplementation(
    (input: RequestInfo | URL, init?: RequestInit) => {
      const { url, method } = requestOf(input, init);
      const path = url.pathname.replace(/^\/api\/v1/, '');
      const common = commonResponse(path, permissions);
      if (common) return Promise.resolve(common);
      const matched = handler(path, url, method, init);
      if (matched) return Promise.resolve(matched);
      return Promise.resolve(jsonResponse({ code: 'NOT_FOUND' }, 404));
    },
  );
}

function renderAdvanceRoutes(initialEntry: string, ui?: ReactNode): void {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <AppProviders queryClient={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        {ui ?? (
          <Routes>
            <Route path={paths.advances} element={<AdvanceListPage />} />
            <Route path="/advances/:id" element={<AdvanceDetailPage />} />
            <Route path="/assets/:id" element={<div>Asset Detail Target</div>} />
            <Route path="/requests/:id" element={<div>Workflow Detail Target</div>} />
          </Routes>
        )}
      </MemoryRouter>
    </AppProviders>,
  );
}

describe('Advance feature UI', () => {
  beforeEach(() => {
    localStorage.setItem('hrm.workingCompany', COMPANY_ID);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('lists advances, shows overdue tag, switches to unsettled tab and updates settings', async () => {
    const user = userEvent.setup();
    const listQueries: string[] = [];
    let deadlineDays = 15;

    stubFetch(['ADVANCES:VIEW', 'ADVANCES:CREATE', 'ADVANCES:UPDATE'], (path, url, method) => {
      if (path === `/companies/${COMPANY_ID}/advances` && method === 'GET') {
        listQueries.push(url.searchParams.toString());
        return jsonResponse({
          content: [
            advanceSummary({
              status: 'DISBURSED',
              disbursedAmount: 5000000,
              settlementDueDate: '2026-12-01',
              overdue: true,
            }),
          ],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        });
      }
      if (path === `/companies/${COMPANY_ID}/advance-settings` && method === 'GET') {
        return jsonResponse({ companyId: COMPANY_ID, settlementDeadlineDays: deadlineDays });
      }
      if (path === `/companies/${COMPANY_ID}/advance-settings` && method === 'PUT') {
        deadlineDays = 30;
        return jsonResponse({ companyId: COMPANY_ID, settlementDeadlineDays: 30 });
      }
      return undefined;
    });

    renderAdvanceRoutes(paths.advances);

    expect(await screen.findByText('ADV-2026-0001')).toBeInTheDocument();
    expect(screen.getByText('Quá hạn')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Chưa quyết toán' }));
    await waitFor(() => {
      expect(listQueries.some((q) => q.includes('unsettledOnly=true'))).toBe(true);
    });

    await user.click(screen.getByRole('button', { name: /Cấu hình hạn quyết toán/i }));
    const dialog = await screen.findByRole('dialog');
    const spin = within(dialog).getByRole('spinbutton');
    await user.clear(spin);
    await user.type(spin, '30');
    await user.click(within(dialog).getByRole('button', { name: 'Lưu cấu hình' }));

    await waitFor(() => {
      expect(deadlineDays).toBe(30);
    });
  });

  it('shows unsettled warning in create modal and submits a new advance request', async () => {
    const user = userEvent.setup();
    let createdCalled = false;

    stubFetch(['ADVANCES:VIEW', 'ADVANCES:CREATE'], (path, _url, method) => {
      if (path === `/companies/${COMPANY_ID}/advances` && method === 'GET') {
        return jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
      }
      if (path === `/companies/${COMPANY_ID}/advances/unsettled-summary` && method === 'GET') {
        return jsonResponse({ count: 2, totalDisbursed: 3000000 });
      }
      if (path === `/companies/${COMPANY_ID}/advances` && method === 'POST') {
        createdCalled = true;
        return jsonResponse(advanceDetail(), 201);
      }
      if (path === `/advances/${ADVANCE_ID}` && method === 'GET') {
        return jsonResponse(advanceDetail());
      }
      return undefined;
    });

    renderAdvanceRoutes(paths.advances);

    await user.click(await screen.findByRole('button', { name: /Đề nghị tạm ứng/i }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText(/2 phiếu tạm ứng chưa quyết toán/i)).toBeInTheDocument();

    const amountInput = within(dialog).getByRole('spinbutton');
    await user.type(amountInput, '5000000');
    const purposeInput = within(dialog).getByLabelText('Mục đích mua sắm');
    await user.type(purposeInput, 'Mua bàn phím cơ');
    await user.click(within(dialog).getByRole('button', { name: 'Gửi đề nghị' }));

    await waitFor(() => {
      expect(createdCalled).toBe(true);
    });
    expect(await screen.findByText('ADV-2026-0001')).toBeInTheDocument();
  });

  it('explains a refusal for a non-employee and labels the cancel button (TASK-065)', async () => {
    const user = userEvent.setup();
    let posted = false;

    stubFetch(['ADVANCES:VIEW', 'ADVANCES:CREATE'], (path, _url, method) => {
      if (path === `/companies/${COMPANY_ID}/advances` && method === 'GET') {
        return jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
      }
      if (path === `/companies/${COMPANY_ID}/advances/unsettled-summary` && method === 'GET') {
        return jsonResponse({ count: 0, totalDisbursed: 0 });
      }
      if (path === `/companies/${COMPANY_ID}/advances` && method === 'POST') {
        posted = true;
        return jsonResponse(
          { status: 422, code: 'ADVANCE_INVALID_EMPLOYEE', detail: 'Not a working employee' },
          422,
        );
      }
      return undefined;
    });

    renderAdvanceRoutes(paths.advances);

    await user.click(await screen.findByRole('button', { name: /Đề nghị tạm ứng/i }));
    const dialog = await screen.findByRole('dialog');
    // AC2: the cancel button is translated
    expect(within(dialog).getByRole('button', { name: 'Huỷ' })).toBeInTheDocument();

    // AC3/AC4: the amount is typed into the shared money input
    const amountInput = within(dialog).getByLabelText('Số tiền tạm ứng (VND)');
    await user.type(amountInput, '100000');
    expect(amountInput).toHaveValue('100.000');
    await user.type(within(dialog).getByLabelText('Mục đích mua sắm'), 'Mua giấy in');
    await user.click(within(dialog).getByRole('button', { name: 'Gửi đề nghị' }));

    // AC1: the reason is shown instead of the generic message
    expect(
      await within(dialog).findByText(
        'Tài khoản của bạn chưa gắn với hồ sơ nhân viên đang làm việc tại công ty này nên không thể đề nghị tạm ứng',
      ),
    ).toBeInTheDocument();
    expect(posted).toBe(true);
  });

  it('allows HR to disburse and requester to upload receipt and submit settlement', async () => {
    const user = userEvent.setup();
    let current = advanceDetail({ status: 'PENDING_DISBURSEMENT' });

    stubFetch(['ADVANCES:VIEW', 'ADVANCES:CREATE', 'ADVANCES:UPDATE'], (path, _url, method) => {
      if (path === `/advances/${ADVANCE_ID}` && method === 'GET') {
        return jsonResponse(current);
      }
      if (path === `/advances/${ADVANCE_ID}/disburse` && method === 'POST') {
        current = advanceDetail({
          status: 'DISBURSED',
          disbursedAmount: 5000000,
          disbursedDate: '2026-12-14',
          disbursementMethod: 'BANK_TRANSFER',
          settlementDueDate: '2026-12-29',
          version: 2,
        });
        return jsonResponse(current);
      }
      if (path === `/advances/${ADVANCE_ID}/receipts` && method === 'POST') {
        return jsonResponse(
          {
            attachmentId: RECEIPT_ID,
            originalName: 'hoa-don.pdf',
            contentType: 'application/pdf',
            sizeBytes: 12000,
          },
          201,
        );
      }
      if (path === `/advances/${ADVANCE_ID}/settlement` && method === 'PUT') {
        current = {
          ...current,
          status: 'PENDING_CONFIRMATION',
          totalSpent: 4500000,
          differenceAmount: -500000,
          version: 3,
          lines: [
            {
              id: LINE_ID,
              position: 1,
              description: 'Bàn phím Keychron',
              purchaseDate: '2026-12-14',
              amount: 4500000,
              receiptAttachmentId: RECEIPT_ID,
              receiptName: 'hoa-don.pdf',
              noReceiptReason: null,
              assetId: null,
              assetCode: null,
            },
          ],
        };
        return jsonResponse(current);
      }
      return undefined;
    });

    renderAdvanceRoutes(paths.advance(ADVANCE_ID));

    await user.click(await screen.findByRole('button', { name: 'Xác nhận chi tiền' }));
    const disburseDialog = await screen.findByRole('dialog');
    await user.click(within(disburseDialog).getByRole('button', { name: 'Xác nhận đã chi' }));

    expect(await screen.findByText('Quyết toán & chứng từ')).toBeInTheDocument();

    const fileInput = screen.getByTestId('receipt-file-input');
    const pdfFile = new File(['%PDF-1.4'], 'hoa-don.pdf', { type: 'application/pdf' });
    fireEvent.change(fileInput, { target: { files: [pdfFile] } });

    expect(await screen.findByRole('button', { name: /hoa-don\.pdf/i })).toBeInTheDocument();

    const itemNameInput = screen.getByPlaceholderText('Nội dung chi');
    await user.type(itemNameInput, 'Bàn phím Keychron');

    const amountInput = screen.getByPlaceholderText('Thành tiền');
    await user.clear(amountInput);
    await user.type(amountInput, '4500000');

    const receiptSelect = screen.getByRole('combobox');
    fireEvent.mouseDown(receiptSelect);
    const option = await screen.findByTitle('hoa-don.pdf');
    fireEvent.click(option);

    expect(await screen.findByText(/Nhân viên hoàn lại 500\.000 đ/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Gửi quyết toán' }));
    expect(await screen.findByText('Chờ duyệt quyết toán')).toBeInTheDocument();
  });

  it('allows HR to confirm settlement and create asset from settlement line', async () => {
    const user = userEvent.setup();
    let current = advanceDetail({
      status: 'PENDING_CONFIRMATION',
      disbursedAmount: 5000000,
      disbursedDate: '2026-12-14',
      totalSpent: 4500000,
      differenceAmount: -500000,
      version: 3,
      lines: [
        {
          id: LINE_ID,
          position: 1,
          description: 'Bàn phím Keychron',
          purchaseDate: '2026-12-14',
          amount: 4500000,
          receiptAttachmentId: RECEIPT_ID,
          receiptName: 'hoa-don.pdf',
          noReceiptReason: null,
          assetId: null,
          assetCode: null,
        },
      ],
    });

    stubFetch(['ADVANCES:VIEW', 'ADVANCES:UPDATE', 'ASSETS:CREATE'], (path, _url, method) => {
      if (path === `/advances/${ADVANCE_ID}` && method === 'GET') {
        return jsonResponse(current);
      }
      if (path === `/advances/${ADVANCE_ID}/settlement/confirm` && method === 'POST') {
        current = { ...current, status: 'SETTLED', version: 4 };
        return jsonResponse(current);
      }
      if (path === '/asset-types' && method === 'GET') {
        return jsonResponse([
          {
            id: ASSET_TYPE_ID,
            companyId: COMPANY_ID,
            codePrefix: 'KB',
            name: 'Bàn phím',
            active: true,
            version: 1,
          },
        ]);
      }
      if (
        path === `/advances/${ADVANCE_ID}/settlement-lines/${LINE_ID}/asset` &&
        method === 'POST'
      ) {
        const firstLine = (current.lines as Record<string, unknown>[])[0];
        current = {
          ...current,
          version: 5,
          lines: [
            {
              ...firstLine,
              assetId: CREATED_ASSET_ID,
              assetCode: 'KB-0001',
            },
          ],
        };
        return jsonResponse(current);
      }
      return undefined;
    });

    renderAdvanceRoutes(paths.advance(ADVANCE_ID));

    await user.click(await screen.findByRole('button', { name: 'Xác nhận quyết toán' }));
    const confirmDialog = await screen.findByRole('dialog');
    await user.click(within(confirmDialog).getByRole('button', { name: 'Xác nhận quyết toán' }));

    const createAssetBtn = await screen.findByRole('button', { name: 'Tạo tài sản' });
    await user.click(createAssetBtn);

    const assetDialog = await screen.findByRole('dialog');
    expect(within(assetDialog).getByDisplayValue('Bàn phím Keychron')).toBeInTheDocument();
    await user.click(within(assetDialog).getByRole('button', { name: 'Tạo tài sản' }));

    expect(await screen.findByText('Đã tạo tài sản')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'KB-0001' })).toHaveAttribute(
      'href',
      `/assets/${CREATED_ASSET_ID}`,
    );
  });

  it('requires a reason before returning settlement and submits reason via shared modal', async () => {
    const user = userEvent.setup();
    let returnCalls = 0;
    let current = advanceDetail({
      status: 'PENDING_CONFIRMATION',
      disbursedAmount: 5000000,
      disbursedDate: '2026-12-14',
      totalSpent: 4500000,
      differenceAmount: -500000,
      version: 3,
      lines: [
        {
          id: LINE_ID,
          position: 1,
          description: 'Bàn phím Keychron',
          purchaseDate: '2026-12-14',
          amount: 4500000,
          receiptAttachmentId: RECEIPT_ID,
          receiptName: 'hoa-don.pdf',
          noReceiptReason: null,
          assetId: null,
          assetCode: null,
        },
      ],
    });

    stubFetch(['ADVANCES:VIEW', 'ADVANCES:UPDATE'], (path, _url, method) => {
      if (path === `/advances/${ADVANCE_ID}` && method === 'GET') {
        return jsonResponse(current);
      }
      if (path === `/advances/${ADVANCE_ID}/settlement/return` && method === 'POST') {
        returnCalls += 1;
        current = {
          ...current,
          status: 'DISBURSED',
          returnReason: 'Thiếu hóa đơn VAT',
          version: 4,
        };
        return jsonResponse(current);
      }
      return undefined;
    });

    renderAdvanceRoutes(paths.advance(ADVANCE_ID));

    await user.click(await screen.findByRole('button', { name: 'Trả lại để bổ sung' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Trả lại' }));
    expect(returnCalls).toBe(0);

    await user.type(within(dialog).getByPlaceholderText('Lý do trả lại'), 'Thiếu hóa đơn VAT');
    await user.click(within(dialog).getByRole('button', { name: 'Trả lại' }));

    expect(await screen.findByText(/Lý do trả lại: Thiếu hóa đơn VAT/i)).toBeInTheDocument();
    expect(returnCalls).toBe(1);
    const returnCall = vi.mocked(globalThis.fetch).mock.calls.find(([req]) => {
      const url = req instanceof Request ? req.url : String(req);
      return url.includes(`/advances/${ADVANCE_ID}/settlement/return`);
    });
    const rawBody =
      returnCall?.[0] instanceof Request
        ? await returnCall[0].clone().text()
        : typeof returnCall?.[1]?.body === 'string'
          ? returnCall[1].body
          : '';
    expect(JSON.parse(rawBody)).toEqual({ version: 3, reason: 'Thiếu hóa đơn VAT' });
  });
});
