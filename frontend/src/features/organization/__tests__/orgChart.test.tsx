import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';

const api = `${window.location.origin}/api/v1`;
const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const BRANCH_ID = '0190f0d6-0000-7000-8000-0000000000a1';
const DEPT_ID = '0190f0d6-0000-7000-8000-0000000000a2';
const TEAM_ID = '0190f0d6-0000-7000-8000-0000000000a3';

const CHART = {
  companies: [{ id: COMPANY_ID, code: 'PIG', name: 'Công ty Chăn nuôi PIG', employeeCount: 12 }],
  units: [
    {
      id: BRANCH_ID,
      companyId: COMPANY_ID,
      parentId: null,
      code: 'CN-HN',
      name: 'Chi nhánh Hà Nội',
      type: 'BRANCH',
      headEmployeeId: '0190f0d6-0000-7000-8000-0000000001e1',
      headName: 'Trần Giám Đốc',
      directEmployeeCount: 2,
      totalEmployeeCount: 12,
    },
    {
      id: DEPT_ID,
      companyId: COMPANY_ID,
      parentId: BRANCH_ID,
      code: 'KD',
      name: 'Phòng Kinh doanh',
      type: 'DEPARTMENT',
      headEmployeeId: null,
      headName: null,
      directEmployeeCount: 4,
      totalEmployeeCount: 10,
    },
    {
      id: TEAM_ID,
      companyId: COMPANY_ID,
      parentId: DEPT_ID,
      code: 'KD-MB',
      name: 'Tổ Miền Bắc',
      type: 'DEPARTMENT',
      headEmployeeId: '0190f0d6-0000-7000-8000-0000000001e2',
      headName: 'Lê Tổ Trưởng',
      directEmployeeCount: 6,
      totalEmployeeCount: 6,
    },
  ],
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
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderOrgChart() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/org-chart'] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return { queryClient, router };
}

describe('OrgChartPage', () => {
  it('rendersTreeWithHeadsAndCounts', async () => {
    server.use(http.get(`${api}/org-chart`, () => HttpResponse.json(CHART)));

    renderOrgChart();

    expect(
      await screen.findByText('Công ty Chăn nuôi PIG', {}, { timeout: 10_000 }),
    ).toBeInTheDocument();
    expect(screen.getByText('Chi nhánh Hà Nội')).toBeInTheDocument();
    expect(screen.getByText('Trần Giám Đốc')).toBeInTheDocument();
    expect(screen.getAllByText(/12 nhân sự/)).toHaveLength(2);
    expect(screen.getByText('Phòng Kinh doanh')).toBeInTheDocument();
    expect(screen.getByText('Tổ Miền Bắc')).toBeInTheDocument();
  });

  it('showsUnassignedLabelWhenNoActiveHead', async () => {
    server.use(http.get(`${api}/org-chart`, () => HttpResponse.json(CHART)));

    renderOrgChart();

    const deptNode = await screen.findByRole('button', { name: /^Phòng Kinh doanh/ });
    expect(within(deptNode).getByText('Chưa có trưởng đơn vị')).toBeInTheDocument();
  });

  it('opensMemberDrawerOnUnitClick', async () => {
    const requestedUrls: string[] = [];
    server.use(
      http.get(`${api}/org-chart`, () => HttpResponse.json(CHART)),
      http.get(`${api}/directory`, ({ request }) => {
        requestedUrls.push(request.url);
        return HttpResponse.json({
          content: [
            {
              id: '0190f0d6-0000-7000-8000-0000000001e3',
              fullName: 'Phạm Kiêm Nhiệm',
              jobTitle: 'Kỹ sư',
              unitId: BRANCH_ID,
              unitName: 'Chi nhánh Hà Nội',
              companyId: COMPANY_ID,
              companyName: 'Công ty Chăn nuôi PIG',
              email: 'kn@hrmpig.vn',
              phone: '0912345678',
              concurrentPosts: [
                { unitId: DEPT_ID, unitName: 'Phòng Kinh doanh', jobTitle: 'Phó phòng' },
              ],
            },
          ],
          page: 0,
          size: 50,
          totalElements: 1,
          totalPages: 1,
        });
      }),
    );

    const user = userEvent.setup();
    renderOrgChart();

    await user.click(await screen.findByRole('button', { name: /^Phòng Kinh doanh/ }));

    const drawer = await screen.findByRole('dialog');
    expect(within(drawer).getByText('Phạm Kiêm Nhiệm')).toBeInTheDocument();
    expect(within(drawer).getByText('Kiêm nhiệm')).toBeInTheDocument();
    const link = within(drawer).getByRole('link', { name: /Xem trong Danh bạ/i });
    expect(link).toHaveAttribute('href', `/directory?unitId=${DEPT_ID}&companyId=${COMPANY_ID}`);
    await waitFor(() => {
      expect(requestedUrls.some((u) => u.includes(`unitId=${DEPT_ID}`))).toBe(true);
    });
  });

  it('searchesHighlightsAndTogglesExpandAll', async () => {
    server.use(http.get(`${api}/org-chart`, () => HttpResponse.json(CHART)));

    const user = userEvent.setup();
    renderOrgChart();

    await screen.findByText('Tổ Miền Bắc');

    // Collapse all hides child unit
    await user.click(screen.getByRole('button', { name: 'Thu gọn tất cả' }));
    expect(screen.queryByText('Tổ Miền Bắc')).not.toBeInTheDocument();

    // Searching unit auto-expands ancestors and highlights matched node
    await user.type(screen.getByRole('searchbox'), 'mien bac');
    const matchBtn = await screen.findByRole('button', { name: /Tổ Miền Bắc/ });
    expect(matchBtn).toHaveAttribute('data-highlighted', 'true');

    // Expand all shows everything
    await user.clear(screen.getByRole('searchbox'));
    await user.click(screen.getByRole('button', { name: 'Mở rộng tất cả' }));
    expect(await screen.findByText('Tổ Miền Bắc')).toBeInTheDocument();
  });

  it('showsEmptyAndErrorStates', async () => {
    let fail = true;
    server.use(
      http.get(`${api}/org-chart`, () =>
        fail
          ? HttpResponse.json(
              { type: 'about:blank', title: 'Error', status: 500, code: 'INTERNAL_ERROR' },
              { status: 500 },
            )
          : HttpResponse.json({ companies: [], units: [] }),
      ),
    );

    const user = userEvent.setup();
    renderOrgChart();

    expect(await screen.findByRole('button', { name: 'Thử lại' })).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(await screen.findByText(/Chưa có dữ liệu sơ đồ tổ chức/i)).toBeInTheDocument();
  });
});
