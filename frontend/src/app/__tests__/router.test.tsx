import { render, screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, matchRoutes, RouterProvider } from 'react-router';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../providers';
import { routes } from '../router';

// Logged-in session: every app route except /login sits behind RequireAuth.
const server = setupServer(
  http.get(`${window.location.origin}/api/v1/auth/me`, () =>
    HttpResponse.json({
      id: '0190f0d6-0000-7000-8000-000000000001',
      email: 'admin@example.com',
      systemAdmin: false,
      companies: [],
      scope: { wholeGroup: false, companies: {} },
    }),
  ),
  http.get(`${window.location.origin}/api/v1/companies`, () => HttpResponse.json([])),
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterAll(() => {
  server.close();
});

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  return render(
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('routes', () => {
  it('shows Vietnamese 404 for unknown path', async () => {
    renderAt('/khong-ton-tai');

    expect(
      await screen.findByRole('heading', { name: 'Không tìm thấy trang' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Về trang chủ' })).toHaveAttribute('href', '/');
  });

  it('renders home inside layout', async () => {
    renderAt('/');

    expect(await screen.findByRole('banner')).toHaveTextContent('HRM-PIG');
    expect(screen.getByRole('main')).toBeInTheDocument();
  });

  it.each([
    ['/me', 'employee.nav.mine'],
    ['/employees', 'employee.nav.list'],
    ['/employees/new', 'employee.list.add'],
    ['/employees/0190f0d6-0000-7000-8000-0000000000e1', 'layout.crumbs.employee'],
    ['/units', 'organization.nav.tree'],
    ['/directory', 'organization.nav.directory'],
    ['/org-chart', 'organization.nav.orgChart'],
    ['/companies', 'organization.nav.companies'],
    ['/roles', 'access.nav.roles'],
    ['/accounts', 'access.nav.accounts'],
    ['/audit-logs', 'reporting.nav.auditLogs'],
    ['/reports/dashboard', 'reporting.nav.dashboard'],
    ['/reports/headcount', 'reporting.nav.headcount'],
    ['/correspondence/registers', 'correspondence.nav.registers'],
    ['/correspondence/incoming', 'correspondence.nav.incoming'],
    [
      '/correspondence/incoming/0190f0d6-0000-7000-8000-0000000000e1',
      'layout.crumbs.incomingLetter',
    ],
    ['/correspondence/outgoing', 'correspondence.nav.outgoing'],
    [
      '/correspondence/outgoing/0190f0d6-0000-7000-8000-0000000000e1',
      'layout.crumbs.outgoingLetter',
    ],
    ['/system-status', 'layout.items.systemStatus'],
  ])('opens every page at its English URL: %s', (url, crumb) => {
    const matched = matchRoutes(routes, url) ?? [];
    const crumbs = matched.map(
      (match) => (match.route.handle as { crumb?: string } | undefined)?.crumb,
    );

    // an index route has no crumb of its own: the page's crumb is the last one set
    expect(crumbs.filter((c) => c !== undefined).at(-1)).toBe(crumb);
  });

  it.each(['/login', '/activate'])('opens %s outside the app frame', (url) => {
    const matched = matchRoutes(routes, url) ?? [];

    expect(matched.map((match) => match.route.path)).toEqual([url]);
  });

  it('an old Vietnamese URL shows the not-found page', async () => {
    renderAt('/nhan-su');

    expect(
      await screen.findByRole('heading', { name: 'Không tìm thấy trang' }),
    ).toBeInTheDocument();
  });
});
