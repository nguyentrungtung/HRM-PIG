import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import { api as httpClient } from '../../../shared/api/client';
import { identityKeys } from '../api/useAuth';

const api = `${window.location.origin}/api/v1`;
const server = setupServer(
  http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
  http.get(`${api}/auth/me`, () =>
    HttpResponse.json({ code: 'COMMON_UNAUTHENTICATED' }, { status: 401 }),
  ),
);

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterAll(() => {
  server.close();
});

describe('RequireAuth', () => {
  it('redirects to login when there is no session', async () => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const router = createMemoryRouter(routes, { initialEntries: ['/system-status'] });
    render(
      <AppProviders queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>,
    );

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
  });

  it('clears cached domain queries on 401 unauthorized outside /auth/*', async () => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    queryClient.setQueryData(identityKeys.me(), {
      id: 'acc-1',
      email: 'hr@hrm.local',
      systemAdmin: false,
      companies: [],
      scope: { wholeGroup: false, companies: {} },
    });
    queryClient.setQueryData(['payroll', 'acc-1', 'variables', 'c1'], [{ code: 'luong_co_ban' }]);
    server.use(
      http.get(`${api}/auth/me`, () =>
        HttpResponse.json({
          id: 'acc-1',
          email: 'hr@hrm.local',
          systemAdmin: false,
          companies: [],
          scope: { wholeGroup: false, companies: {} },
        }),
      ),
      http.get(`${api}/companies`, () =>
        HttpResponse.json({ code: 'COMMON_UNAUTHENTICATED' }, { status: 401 }),
      ),
      http.get(`${api}/health`, () => HttpResponse.json({ status: 'UP' })),
    );
    const router = createMemoryRouter(routes, { initialEntries: ['/system-status'] });
    render(
      <AppProviders queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>,
    );

    await httpClient.GET('/companies');
    await waitFor(() => {
      expect(queryClient.getQueryData(['payroll', 'acc-1', 'variables', 'c1'])).toBeUndefined();
      expect(queryClient.getQueryData(identityKeys.me())).toBeNull();
    });
  });
});
