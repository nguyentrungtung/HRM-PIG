import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';

const api = `${window.location.origin}/api/v1`;
const COMPANY_A = '0190f0d6-0000-7000-8000-0000000000c1';
const COMPANY_B = '0190f0d6-0000-7000-8000-0000000000c2';
const UNIT_A = '0190f0d6-0000-7000-8000-0000000000a1';
const UNIT_B = '0190f0d6-0000-7000-8000-0000000000a2';

const ORG_CHART_DATA = {
  companies: [
    { id: COMPANY_A, code: 'PIG', name: 'Công ty PIG', employeeCount: 2 },
    { id: COMPANY_B, code: 'FEED', name: 'Công ty FEED', employeeCount: 1 },
  ],
  units: [
    {
      id: UNIT_A,
      companyId: COMPANY_A,
      parentId: null,
      code: 'KD',
      name: 'Phòng Kinh doanh',
      type: 'DEPARTMENT',
      headEmployeeId: null,
      headName: null,
      directEmployeeCount: 2,
      totalEmployeeCount: 2,
    },
    {
      id: UNIT_B,
      companyId: COMPANY_B,
      parentId: null,
      code: 'VH',
      name: 'Phòng Vận hành',
      type: 'DEPARTMENT',
      headEmployeeId: null,
      headName: null,
      directEmployeeCount: 1,
      totalEmployeeCount: 1,
    },
  ],
};

const ENTRY_A = {
  id: '0190f0d6-0000-7000-8000-0000000001e1',
  fullName: 'Nguyễn Văn A',
  jobTitle: 'Chuyên viên kinh doanh',
  unitId: UNIT_A,
  unitName: 'Phòng Kinh doanh',
  companyId: COMPANY_A,
  companyName: 'Công ty PIG',
  email: 'vana@hrmpig.vn',
  phone: '0901234567',
  concurrentPosts: [{ unitId: UNIT_B, unitName: 'Phòng Vận hành', jobTitle: 'Phó phòng vận hành' }],
};

const server = setupServer(
  http.get(`${api}/auth/me`, () =>
    HttpResponse.json({
      id: '0190f0d6-0000-7000-8000-000000000001',
      email: 'user@example.com',
      systemAdmin: false,
      companies: [],
      scope: { wholeGroup: false, companies: {} },
    }),
  ),
  http.get(`${api}/companies`, () => HttpResponse.json([])),
  http.get(`${api}/org-chart`, () => HttpResponse.json(ORG_CHART_DATA)),
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  vi.restoreAllMocks();
});
afterAll(() => {
  server.close();
});

function renderDirectory(initialPath = '/directory') {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [initialPath] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return { queryClient, router };
}

describe('DirectoryPage', () => {
  it('searchesFiltersAndCopiesContact', async () => {
    const queries: string[] = [];
    server.use(
      http.get(`${api}/directory`, ({ request }) => {
        const url = new URL(request.url);
        queries.push(url.search);
        const q = url.searchParams.get('q') ?? '';
        const content = q === '' || q.toLowerCase().includes('văn a') ? [ENTRY_A] : [];
        return HttpResponse.json({
          content,
          page: 0,
          size: 20,
          totalElements: content.length,
          totalPages: content.length > 0 ? 1 : 0,
        });
      }),
    );

    const user = userEvent.setup();
    const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue(undefined);
    renderDirectory();

    expect(await screen.findByText('Nguyễn Văn A', {}, { timeout: 10_000 })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'vana@hrmpig.vn' })).toHaveAttribute(
      'href',
      'mailto:vana@hrmpig.vn',
    );
    expect(screen.getByRole('link', { name: '0901234567' })).toHaveAttribute(
      'href',
      'tel:0901234567',
    );

    const search = screen.getByRole('searchbox');
    await user.clear(search);
    await user.type(search, 'Văn A');
    await waitFor(() => {
      expect(queries.some((q) => q.includes('q=V%C4%83n+A') || q.includes('q=V%C4%83n%20A'))).toBe(
        true,
      );
    });

    await user.click(screen.getByRole('button', { name: /Sao chép email/i }));
    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith('vana@hrmpig.vn');
    });

    await user.click(screen.getByRole('button', { name: /Sao chép số điện thoại/i }));
    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith('0901234567');
    });
  });

  it('rendersPublicFieldsOnly', async () => {
    server.use(
      http.get(`${api}/directory`, () =>
        HttpResponse.json({
          content: [ENTRY_A],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        }),
      ),
    );

    renderDirectory();

    const card = await screen.findByRole('article', { name: 'Nguyễn Văn A' });
    expect(within(card).getByText('Chuyên viên kinh doanh')).toBeInTheDocument();
    expect(within(card).getByText('Phòng Kinh doanh')).toBeInTheDocument();
    expect(within(card).getByText('Công ty PIG')).toBeInTheDocument();
    expect(card.textContent).not.toMatch(/CCCD|địa chỉ|lương|nghỉ việc/i);
  });

  it('showsConcurrentBadgeOnCard', async () => {
    server.use(
      http.get(`${api}/directory`, ({ request }) => {
        const q = new URL(request.url).searchParams.get('q') ?? '';
        const content = q === 'khongco' ? [] : [ENTRY_A];
        return HttpResponse.json({
          content,
          page: 0,
          size: 20,
          totalElements: content.length,
          totalPages: content.length > 0 ? 1 : 0,
        });
      }),
    );

    const user = userEvent.setup();
    renderDirectory();

    expect(
      await screen.findByText(/Kiêm nhiệm: Phó phòng vận hành — Phòng Vận hành/),
    ).toBeInTheDocument();

    // Empty state + reset filters
    await user.type(screen.getByRole('searchbox'), 'khongco');
    expect(await screen.findByText(/Không tìm thấy đồng nghiệp/i)).toBeInTheDocument();
    const clearBtn = screen.getAllByRole('button', { name: /Xoá bộ lọc/i }).at(-1);
    expect(clearBtn).toBeDefined();
    if (clearBtn) await user.click(clearBtn);
    expect(await screen.findByText('Nguyễn Văn A', {}, { timeout: 10_000 })).toBeInTheDocument();
  });

  it('showsErrorWithRetryOnApiFailure', async () => {
    let fail = true;
    server.use(
      http.get(`${api}/directory`, () => {
        if (fail) {
          return HttpResponse.json(
            { type: 'about:blank', title: 'Error', status: 500, code: 'INTERNAL_ERROR' },
            { status: 500 },
          );
        }
        return HttpResponse.json({
          content: [ENTRY_A],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        });
      }),
    );

    const user = userEvent.setup();
    renderDirectory();

    expect(await screen.findByRole('button', { name: 'Thử lại' })).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(await screen.findByText('Nguyễn Văn A', {}, { timeout: 10_000 })).toBeInTheDocument();
  });
});
