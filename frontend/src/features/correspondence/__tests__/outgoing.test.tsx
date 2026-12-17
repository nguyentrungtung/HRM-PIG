import { QueryClient } from '@tanstack/react-query';
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
  type RenderResult,
} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { OutgoingLetterDetailPage } from '../pages/OutgoingLetterDetailPage';
import { OutgoingLettersPage } from '../pages/OutgoingLettersPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const REGISTER_ID = '00000000-0000-0000-0001-000000000002';
const LETTER_ID = '00000000-0000-0000-0002-000000000002';
const SCAN_ID = '00000000-0000-0000-0005-000000000001';

type Handler = (path: string, url: URL, method: string, init?: RequestInit) => Response | undefined;

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function me(permissions: string[]): Response {
  return jsonResponse({
    id: 'acc-1',
    email: 'author@hrm.local',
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

function mockFetch(permissions: string[], handler: Handler): void {
  vi.stubGlobal(
    'fetch',
    vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const { url, method } = requestOf(input, init);
      const path = url.pathname.replace(/^\/api\/v1/, '');
      if (path === '/auth/me') return Promise.resolve(me(permissions));
      if (path === '/auth/csrf') return Promise.resolve(new Response(null, { status: 204 }));
      if (path === '/companies') {
        return Promise.resolve(
          jsonResponse([
            { id: COMPANY_ID, code: 'HRM', name: 'HRM Corp', groupId: 'g1', active: true },
          ]),
        );
      }
      const matched = handler(path, url, method, init);
      if (matched) return Promise.resolve(matched);
      return Promise.resolve(jsonResponse({ message: `Unhandled ${method} ${path}` }, 404));
    }),
  );
}

function renderOutgoing(ui: ReactNode, initialPath: string = paths.outgoingLetters): RenderResult {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <AppProviders queryClient={queryClient}>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path={paths.outgoingLetters} element={ui} />
          <Route path="/correspondence/outgoing/:id" element={ui} />
        </Routes>
      </MemoryRouter>
    </AppProviders>,
  );
}

function baseOutgoingDetail(overrides: Record<string, unknown> = {}): Record<string, unknown> {
  return {
    id: LETTER_ID,
    companyId: COMPANY_ID,
    registerId: REGISTER_ID,
    registerName: 'Sổ công văn đi 2027',
    year: 2027,
    number: null,
    formattedNumber: null,
    subject: 'Thông báo nghỉ lễ',
    content: 'Nội dung dự thảo',
    recipient: 'Toàn thể nhân viên',
    authorEmployeeId: 'emp-1',
    authorAccountId: 'acc-1',
    authorName: 'Nguyễn Soạn Thảo',
    workflowRequestId: null,
    lastRejectionReason: null,
    numberedAt: null,
    publishedAt: null,
    publishedByAccountId: null,
    publishedByName: null,
    draftAttachmentId: null,
    draftAttachmentName: null,
    scanAttachmentId: null,
    scanAttachmentName: null,
    status: 'DRAFT',
    approvalSteps: [],
    createdAt: '2027-04-01T08:00:00Z',
    updatedAt: '2027-04-01T08:00:00Z',
    version: 0,
    ...overrides,
  };
}

describe('Outgoing correspondence UI', () => {
  beforeEach(() => {
    localStorage.setItem('workspace:company:acc-1', COMPANY_ID);
    document.cookie = 'XSRF-TOKEN=test-csrf; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  it('renders empty state, mineOnly tab filter, and error state on list', async () => {
    const user = userEvent.setup();
    const seenMine: (string | null)[] = [];
    mockFetch(['CORRESPONDENCE:VIEW', 'CORRESPONDENCE:CREATE'], (path, url) => {
      if (path === `/companies/${COMPANY_ID}/correspondence/outgoing`) {
        seenMine.push(url.searchParams.get('mineOnly'));
        if (url.searchParams.get('mineOnly') === 'true') {
          return jsonResponse({ detail: 'Server error' }, 500);
        }
        return jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
      }
      return undefined;
    });

    renderOutgoing(<OutgoingLettersPage />);
    expect(await screen.findByText('Chưa có công văn đi nào')).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: 'Dự thảo của tôi' }));
    await waitFor(() => {
      expect(seenMine).toContain('true');
      expect(screen.getByRole('alert')).toBeInTheDocument();
    });
  });

  it('submits draft and displays assigned outgoing number 42 after approval (AC4)', async () => {
    const user = userEvent.setup();
    let detail = baseOutgoingDetail();
    let listItems: Record<string, unknown>[] = [];
    let createCount = 0;

    const routes: Record<string, () => Response> = {
      [`GET /companies/${COMPANY_ID}/correspondence/registers`]: () =>
        jsonResponse([
          {
            id: REGISTER_ID,
            name: 'Sổ đi 2027',
            code: null,
            direction: 'OUTGOING',
            year: 2027,
            currentNumber: 41,
            isDefault: true,
            active: true,
            version: 0,
          },
        ]),
      [`GET /companies/${COMPANY_ID}/correspondence/outgoing`]: () =>
        jsonResponse({
          content: listItems,
          page: 0,
          size: 20,
          totalElements: listItems.length,
          totalPages: 1,
        }),
      [`POST /companies/${COMPANY_ID}/correspondence/outgoing`]: () => {
        createCount += 1;
        listItems = [{ ...detail, status: 'DRAFT' }];
        return jsonResponse(detail, 201);
      },
      [`GET /correspondence/outgoing/${LETTER_ID}`]: () => jsonResponse(detail),
      [`POST /correspondence/outgoing/${LETTER_ID}/submit`]: () => {
        detail = baseOutgoingDetail({
          status: 'NUMBERED',
          number: 42,
          formattedNumber: '42/2027',
          numberedAt: '2027-04-02T09:00:00Z',
          approvalSteps: [
            {
              position: 1,
              kind: 'DIRECT_MANAGER',
              state: 'APPROVED',
              approverNames: ['Quản lý'],
              decidedByName: 'Lê Quản Lý',
              decidedAt: '2027-04-02T09:00:00Z',
              reason: null,
            },
          ],
          version: 1,
        });
        return jsonResponse(detail);
      },
    };
    mockFetch(['CORRESPONDENCE:VIEW', 'CORRESPONDENCE:CREATE'], (path, _url, method) =>
      routes[`${method} ${path}`]?.(),
    );

    const firstRender = renderOutgoing(<OutgoingLettersPage />);
    expect(await screen.findByText('Chưa có công văn đi nào')).toBeInTheDocument();

    await user.click(await screen.findByRole('button', { name: /\+ Dự thảo/ }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Trích yếu'), 'Thông báo nghỉ lễ');
    await user.type(within(dialog).getByLabelText('Nơi nhận'), 'Toàn thể nhân viên');
    const saveBtn = within(dialog).getByRole('button', { name: 'Lưu' });
    await user.dblClick(saveBtn);

    expect(await screen.findByText('Thông báo nghỉ lễ')).toBeInTheDocument();
    expect(screen.getByText('Chưa cấp số')).toBeInTheDocument();
    expect(createCount).toBe(1);
    firstRender.unmount();

    detail = baseOutgoingDetail();
    renderOutgoing(<OutgoingLetterDetailPage />, paths.outgoingLetter(LETTER_ID));
    expect(await screen.findByRole('heading', { name: /Chưa cấp số/ })).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: /Trình ký/ }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /42\/2027/ })).toBeInTheDocument();
      expect(screen.getAllByText('Đã cấp số').length).toBeGreaterThan(0);
      expect(screen.getByText(/Lê Quản Lý/)).toBeInTheDocument();
    });
  });

  it('returns draft to editable state with rejection reason when rejected (AC6)', async () => {
    const detail = baseOutgoingDetail({
      status: 'DRAFT',
      lastRejectionReason: 'Sai thể thức',
      approvalSteps: [
        {
          position: 1,
          kind: 'DIRECT_MANAGER',
          state: 'REJECTED',
          approverNames: ['Quản lý'],
          decidedByName: 'Lê Quản Lý',
          decidedAt: '2027-04-02T09:00:00Z',
          reason: 'Sai thể thức',
        },
      ],
    });
    mockFetch(['CORRESPONDENCE:VIEW', 'CORRESPONDENCE:CREATE'], (path, _url, method) => {
      if (path === `/correspondence/outgoing/${LETTER_ID}` && method === 'GET') {
        return jsonResponse(detail);
      }
      return undefined;
    });

    renderOutgoing(<OutgoingLetterDetailPage />, paths.outgoingLetter(LETTER_ID));
    expect(await screen.findByText(/Dự thảo bị từ chối: Sai thể thức/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Lưu dự thảo/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Trình ký/ })).toBeInTheDocument();
    expect(screen.getByDisplayValue('Thông báo nghỉ lễ')).toBeInTheDocument();
  });

  it('publishes numbered outgoing letter with signed scan', async () => {
    const user = userEvent.setup();
    let detail = baseOutgoingDetail({
      status: 'NUMBERED',
      number: 42,
      formattedNumber: '42/2027',
      numberedAt: '2027-04-02T09:00:00Z',
      version: 1,
    });
    mockFetch(['CORRESPONDENCE:VIEW', 'CORRESPONDENCE:UPDATE'], (path, _url, method) => {
      if (path === `/correspondence/outgoing/${LETTER_ID}` && method === 'GET') {
        return jsonResponse(detail);
      }
      if (path === `/companies/${COMPANY_ID}/correspondence/attachments` && method === 'POST') {
        return jsonResponse({
          id: SCAN_ID,
          originalName: 'signed.pdf',
          contentType: 'application/pdf',
          size: 1024,
        });
      }
      if (path === `/correspondence/outgoing/${LETTER_ID}/publish` && method === 'POST') {
        detail = {
          ...detail,
          status: 'PUBLISHED',
          scanAttachmentId: SCAN_ID,
          scanAttachmentName: 'signed.pdf',
          publishedAt: '2027-04-02T10:00:00Z',
          version: 2,
        };
        return jsonResponse(detail);
      }
      return undefined;
    });

    renderOutgoing(<OutgoingLetterDetailPage />, paths.outgoingLetter(LETTER_ID));
    await user.click(await screen.findByRole('button', { name: /Phát hành/ }));
    const dialog = await screen.findByRole('dialog');
    const fileInput = dialog.querySelector('input[type="file"]');
    if (!fileInput) throw new Error('missing upload input');
    fireEvent.change(fileInput, {
      target: { files: [new File(['%PDF'], 'signed.pdf', { type: 'application/pdf' })] },
    });
    expect(await within(dialog).findByText('signed.pdf')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Phát hành' }));

    await waitFor(() => {
      expect(screen.getAllByText('Đã phát hành').length).toBeGreaterThan(0);
      expect(screen.getByText('signed.pdf')).toBeInTheDocument();
    });
  });
});
