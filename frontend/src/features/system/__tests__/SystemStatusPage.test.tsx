import { QueryClient } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';

// the first render of a file also loads the lazy page chunk and the app frame — slower than the 1 s findBy default on CI
const FIRST_LOAD = { timeout: 10_000 };

const healthUrl = `${window.location.origin}/api/v1/health`;
const meUrl = `${window.location.origin}/api/v1/auth/me`;
// Logged-in session: the status page sits behind RequireAuth.
const server = setupServer(
  http.get(meUrl, () =>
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
afterEach(() => {
  server.resetHandlers();
});
afterAll(() => {
  server.close();
});

function renderStatusPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/system-status'] });
  return render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

describe('SystemStatusPage', () => {
  it('shows healthy status', async () => {
    server.use(http.get(healthUrl, () => HttpResponse.json({ status: 'ok' })));

    renderStatusPage();

    expect(await screen.findByText('Hệ thống đang hoạt động', {}, FIRST_LOAD)).toBeInTheDocument();
  });

  it('shows error and retries', async () => {
    server.use(http.get(healthUrl, () => new HttpResponse(null, { status: 503 })));
    renderStatusPage();

    expect(await screen.findByText('Không kết nối được máy chủ')).toBeInTheDocument();

    server.use(http.get(healthUrl, () => HttpResponse.json({ status: 'ok' })));
    await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }));

    expect(await screen.findByText('Hệ thống đang hoạt động')).toBeInTheDocument();
  });
});
