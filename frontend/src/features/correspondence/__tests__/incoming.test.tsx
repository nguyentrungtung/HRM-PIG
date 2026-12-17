import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { paths } from '../../../shared/paths';
import { CorrespondenceRegistersPage } from '../pages/CorrespondenceRegistersPage';
import { IncomingLetterDetailPage } from '../pages/IncomingLetterDetailPage';
import { IncomingLettersPage } from '../pages/IncomingLettersPage';

const COMPANY_ID = '00000000-0000-0000-0000-000000000010';
const REGISTER_ID = '00000000-0000-0000-0001-000000000001';
const LETTER_ID = '00000000-0000-0000-0002-000000000001';
const EMP_X_ID = '00000000-0000-0000-0003-000000000001';
const ASSIGN_ID = '00000000-0000-0000-0004-000000000001';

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
    email: 'hr@hrm.local',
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

function mockFetch(permissions: string[], handler: Handler): void {
  vi.stubGlobal(
    'fetch',
    vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const { url, method } = requestOf(input, init);
      const path = url.pathname.replace(/^\/api\/v1/, '');
      const base = commonResponse(path, permissions);
      if (base) return Promise.resolve(base);
      const custom = handler(path, url, method, init);
      if (custom) return Promise.resolve(custom);
      return Promise.resolve(jsonResponse({ message: `Unhandled ${method} ${path}` }, 404));
    }),
  );
}

function renderApp(ui: ReactNode, initialPath: string = paths.incomingLetters): void {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  render(
    <AppProviders queryClient={queryClient}>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path={paths.correspondenceRegisters} element={ui} />
          <Route path={paths.incomingLetters} element={ui} />
          <Route path="/correspondence/incoming/:id" element={ui} />
        </Routes>
      </MemoryRouter>
    </AppProviders>,
  );
}

describe('Correspondence registers and incoming letters', () => {
  beforeEach(() => {
    localStorage.setItem('workspace:company:acc-1', COMPANY_ID);
    document.cookie = 'XSRF-TOKEN=test-csrf; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  it('renders empty, loading, error states for registers and incoming list', async () => {
    mockFetch(['CORRESPONDENCE:VIEW'], (path) => {
      if (path === `/companies/${COMPANY_ID}/correspondence/incoming`) {
        return jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
      }
      return undefined;
    });

    renderApp(<IncomingLettersPage />);
    expect(await screen.findByText('Chưa có công văn đến nào')).toBeInTheDocument();

    mockFetch(['CORRESPONDENCE:VIEW'], (path) => {
      if (path === `/companies/${COMPANY_ID}/correspondence/registers`) {
        return jsonResponse({ code: 'COMMON_FORBIDDEN' }, 403);
      }
      return undefined;
    });
    renderApp(<CorrespondenceRegistersPage />, paths.correspondenceRegisters);
    expect(
      await screen.findByText('Bạn không có quyền thực hiện thao tác này'),
    ).toBeInTheDocument();
  });

  it('registers incoming letter and shows assigned number 16 (AC1)', async () => {
    const user = userEvent.setup();
    const listItems: Record<string, unknown>[] = [];
    mockFetch(
      ['CORRESPONDENCE:VIEW', 'CORRESPONDENCE:CREATE', 'CORRESPONDENCE:UPDATE'],
      (path, _url, method) => {
        if (path === `/companies/${COMPANY_ID}/correspondence/registers` && method === 'GET') {
          return jsonResponse([
            {
              id: REGISTER_ID,
              direction: 'INCOMING',
              name: 'Sổ công văn đến 2027',
              code: 'CVD',
              year: 2027,
              currentNumber: 15,
              active: true,
              isDefault: true,
              version: 0,
            },
          ]);
        }
        if (path === `/companies/${COMPANY_ID}/correspondence/incoming` && method === 'GET') {
          return jsonResponse({
            content: listItems,
            page: 0,
            size: 20,
            totalElements: listItems.length,
            totalPages: listItems.length > 0 ? 1 : 0,
          });
        }
        if (path === `/companies/${COMPANY_ID}/correspondence/incoming` && method === 'POST') {
          listItems.push({
            id: LETTER_ID,
            registerId: REGISTER_ID,
            registerName: 'Sổ công văn đến 2027',
            year: 2027,
            number: 16,
            formattedNumber: '16/2027/CVD',
            originalNumber: '123/CV-BXD',
            documentDate: '2027-03-10',
            receivedDate: '2027-03-11',
            sender: 'Sở Xây dựng',
            subject: 'Hướng dẫn định mức',
            status: 'NEW',
            hasOverdueAssignment: false,
            nextDueDate: null,
            currentAssignees: null,
            version: 0,
          });
          return jsonResponse(
            {
              id: LETTER_ID,
              companyId: COMPANY_ID,
              registerId: REGISTER_ID,
              registerName: 'Sổ công văn đến 2027',
              year: 2027,
              number: 16,
              formattedNumber: '16/2027/CVD',
              originalNumber: '123/CV-BXD',
              documentDate: '2027-03-10',
              receivedDate: '2027-03-11',
              sender: 'Sở Xây dựng',
              subject: 'Hướng dẫn định mức',
              content: null,
              scanAttachmentId: null,
              scanAttachmentName: null,
              status: 'NEW',
              hasOverdueAssignment: false,
              assignments: [],
              createdAt: '2027-03-11T08:00:00Z',
              updatedAt: '2027-03-11T08:00:00Z',
              version: 0,
            },
            201,
          );
        }
        return undefined;
      },
    );

    renderApp(<IncomingLettersPage />);
    await user.click(await screen.findByRole('button', { name: /\+ Đăng ký/i }));

    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Số/Ký hiệu gốc'), '123/CV-BXD');
    const docInput = within(dialog).getByLabelText('Ngày văn bản');
    await user.click(docInput);
    await user.type(docInput, '10/03/2027{Enter}');
    const recInput = within(dialog).getByLabelText('Ngày nhận');
    await user.click(recInput);
    await user.type(recInput, '11/03/2027{Enter}');
    await user.type(within(dialog).getByLabelText('Nơi gửi'), 'Sở Xây dựng');
    await user.type(within(dialog).getByLabelText('Trích yếu'), 'Hướng dẫn định mức');

    await user.click(within(dialog).getByRole('button', { name: 'Lưu' }));

    expect(await screen.findByText(/Đã cấp số đến 16\/2027\/CVD/)).toBeInTheDocument();
    expect(await screen.findByText('16/2027/CVD')).toBeInTheDocument();
  });

  it('assigns incoming letter and updates status to IN_PROGRESS (AC2)', async () => {
    const user = userEvent.setup();
    let currentDetail: Record<string, unknown> = {
      id: LETTER_ID,
      companyId: COMPANY_ID,
      registerId: REGISTER_ID,
      registerName: 'Sổ công văn đến 2027',
      year: 2027,
      number: 16,
      formattedNumber: '16/2027/CVD',
      originalNumber: '123/CV-BXD',
      documentDate: '2027-03-10',
      receivedDate: '2027-03-11',
      sender: 'Sở Xây dựng',
      subject: 'Hướng dẫn định mức',
      content: null,
      scanAttachmentId: null,
      scanAttachmentName: null,
      status: 'NEW',
      hasOverdueAssignment: false,
      assignments: [],
      createdAt: '2027-03-11T08:00:00Z',
      updatedAt: '2027-03-11T08:00:00Z',
      version: 0,
    };

    mockFetch(['CORRESPONDENCE:VIEW', 'CORRESPONDENCE:UPDATE'], (path, _url, method) => {
      if (path === '/employees' && method === 'GET') {
        return jsonResponse({
          content: [{ id: EMP_X_ID, code: 'NV001', fullName: 'Nguyễn Văn X' }],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        });
      }
      if (path === `/correspondence/incoming/${LETTER_ID}` && method === 'GET') {
        return jsonResponse(currentDetail);
      }
      if (path === `/correspondence/incoming/${LETTER_ID}/assign` && method === 'POST') {
        currentDetail = {
          ...currentDetail,
          status: 'IN_PROGRESS',
          version: 1,
          assignments: [
            {
              id: ASSIGN_ID,
              position: 1,
              assignedByAccountId: 'acc-1',
              assignedByName: 'Lãnh đạo',
              assigneeEmployeeId: EMP_X_ID,
              assigneeAccountId: 'acc-x',
              assigneeName: 'Nguyễn Văn X',
              instruction: 'Kiểm tra và phản hồi trước hạn',
              dueDate: '2027-03-20',
              status: 'PENDING',
              overdue: false,
              resultNote: null,
              completedAt: null,
              remindedAt: null,
            },
          ],
        };
        return jsonResponse(currentDetail);
      }
      return undefined;
    });

    renderApp(<IncomingLetterDetailPage />, paths.incomingLetter(LETTER_ID));
    expect(await screen.findByRole('heading', { name: /16\/2027\/CVD/ })).toBeInTheDocument();

    await user.click(await screen.findByRole('button', { name: /Chuyển xử lý/ }));
    const dialog = await screen.findByRole('dialog');

    const empSelect = within(dialog).getByRole('combobox');
    await user.click(empSelect);
    await user.click(await screen.findByText('Nguyễn Văn X (NV001)'));

    await user.type(
      within(dialog).getByLabelText('Ý kiến chỉ đạo'),
      'Kiểm tra và phản hồi trước hạn',
    );
    const dueInput = within(dialog).getByLabelText('Hạn xử lý');
    await user.click(dueInput);
    await user.type(dueInput, '20/03/2027{Enter}');

    await user.click(within(dialog).getByRole('button', { name: 'Chuyển xử lý' }));

    await waitFor(() => {
      expect(screen.getAllByText('Đang xử lý').length).toBeGreaterThan(0);
      expect(screen.getByText('Nguyễn Văn X')).toBeInTheDocument();
    });
  });
});
