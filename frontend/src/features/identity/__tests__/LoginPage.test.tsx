import { QueryClient } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';

const api = `${window.location.origin}/api/v1`;
const server = setupServer();
let loggedIn = false;
let loginCalls = 0;

function problem(code: string) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Unauthorized', status: 401, code },
    { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  loggedIn = false;
  loginCalls = 0;
});
afterAll(() => {
  server.close();
});

function useBackend(loginResult: () => Response) {
  server.use(
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      loggedIn
        ? HttpResponse.json({
            id: '0190f0d6-0000-7000-8000-000000000001',
            email: 'admin@example.com',
            systemAdmin: false,
            companies: [],
            scope: { wholeGroup: false, companies: {} },
          })
        : problem('COMMON_UNAUTHENTICATED'),
    ),
    http.post(`${api}/auth/logout`, () => {
      loggedIn = false;
      return new HttpResponse(null, { status: 204 });
    }),
    http.post(`${api}/auth/login`, () => {
      loginCalls++;
      return loginResult();
    }),
  );
}

function renderLogin(at = '/login') {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [at] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return router;
}

async function submit(email: string, password: string) {
  const user = userEvent.setup();
  if (email) await user.type(await screen.findByLabelText('Email'), email);
  if (password) await user.type(await screen.findByLabelText('Mật khẩu'), password);
  await user.click(await screen.findByRole('button', { name: 'Đăng nhập' }));
}

describe('LoginPage', () => {
  it('navigates home after successful login', async () => {
    useBackend(() => {
      loggedIn = true;
      return new HttpResponse(null, { status: 204 });
    });
    const router = renderLogin();

    await submit('admin@example.com', 'admin-password');

    expect(await screen.findByText('admin@example.com')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });

  it('shows generic error on bad credentials', async () => {
    useBackend(() => problem('IDENTITY_BAD_CREDENTIALS'));
    const router = renderLogin();

    await submit('admin@example.com', 'wrong-password');

    expect(await screen.findByRole('alert')).toHaveTextContent('Email hoặc mật khẩu không đúng');
    expect(router.state.location.pathname).toBe('/login');
  });

  it('shows locked message', async () => {
    useBackend(() => problem('IDENTITY_ACCOUNT_LOCKED'));
    renderLogin();

    await submit('admin@example.com', 'any-password');

    expect(await screen.findByRole('alert')).toHaveTextContent('tạm khoá 15 phút');
  });

  it('validates required fields', async () => {
    useBackend(() => new HttpResponse(null, { status: 204 }));
    renderLogin();

    await submit('', '');

    expect(await screen.findByText('Vui lòng nhập email')).toBeInTheDocument();
    expect(await screen.findByText('Vui lòng nhập mật khẩu')).toBeInTheDocument();
    expect(loginCalls).toBe(0);
  });

  it('logs out and returns to the login page', async () => {
    useBackend(() => {
      loggedIn = true;
      return new HttpResponse(null, { status: 204 });
    });
    const router = renderLogin();
    await submit('admin@example.com', 'admin-password');
    await screen.findByText('admin@example.com');

    // logout sits in the account menu of the header (TASK-051 AC7)
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: /admin@example\.com/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Đăng xuất' }));

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
  });

  it('one login after a 401 goes straight to the home page', async () => {
    useBackend(() => {
      loggedIn = true;
      return new HttpResponse(null, { status: 204 });
    });
    // the app remembers "no account" from the 401 that sent it to the login page
    const router = renderLogin('/');
    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');

    await submit('admin@example.com', 'admin-password');

    expect(await screen.findByText('admin@example.com')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(loginCalls).toBe(1);
  });

  it('one login after logging out goes straight to the home page', async () => {
    useBackend(() => {
      loggedIn = true;
      return new HttpResponse(null, { status: 204 });
    });
    const router = renderLogin();
    await submit('admin@example.com', 'admin-password');
    await screen.findByText('admin@example.com');
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: /admin@example\.com/ }));
    await user.click(await screen.findByRole('menuitem', { name: 'Đăng xuất' }));
    await screen.findByRole('heading', { name: 'Đăng nhập' });

    await submit('admin@example.com', 'admin-password');

    expect(await screen.findByText('admin@example.com')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(loginCalls).toBe(2);
  });

  it('says so when the login is accepted but no session is kept', async () => {
    // e.g. a Secure cookie over plain http: the browser drops it and /auth/me still answers 401
    useBackend(() => new HttpResponse(null, { status: 204 }));
    const router = renderLogin();

    await submit('admin@example.com', 'admin-password');

    expect(await screen.findByRole('alert')).toHaveTextContent('Không đăng nhập được');
    expect(router.state.location.pathname).toBe('/login');
  });

  it('says so when the account cannot be loaded after the login', async () => {
    useBackend(() => new HttpResponse(null, { status: 204 }));
    server.use(http.get(`${api}/auth/me`, () => new HttpResponse(null, { status: 500 })));
    const router = renderLogin();

    await submit('admin@example.com', 'admin-password');

    expect(await screen.findByRole('alert')).toHaveTextContent('Không đăng nhập được');
    expect(router.state.location.pathname).toBe('/login');
  });
});
