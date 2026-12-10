import { render, screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../providers';
import { routes } from '../router';

// Logged-in session: every app route except /dang-nhap sits behind RequireAuth.
const server = setupServer(
  http.get(`${window.location.origin}/api/v1/auth/me`, () =>
    HttpResponse.json({
      id: '0190f0d6-0000-7000-8000-000000000001',
      email: 'admin@example.com',
      systemAdmin: false,
      permissions: [],
      scope: { wholeGroup: false, companies: {} },
    }),
  ),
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
});
