import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AppProviders } from '../../../app/providers';
import { routes } from '../../../app/router';
import type { Session } from '../api/useSecurity';

const api = `${window.location.origin}/api/v1`;
const FIRST_LOAD = { timeout: 10_000 };
const FLOW_TIMEOUT = 20_000;
const CURRENT = 'old-secret-1'; // test-only fixture, kit:allow-secret
const NEW_PASSWORD = 'Hoa-sen-2026'; // test-only fixture, kit:allow-secret

const server = setupServer();
let sessions: Session[] = [];
let sentPasswords: { currentPassword: string; newPassword: string }[] = [];
let ended: string[] = [];

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' });
});
afterEach(() => {
  server.resetHandlers();
  sentPasswords = [];
  ended = [];
});
afterAll(() => {
  server.close();
});

function session(handle: string, browser: string, current = false): Session {
  return {
    handle,
    browser,
    os: 'Windows',
    ip: '10.0.0.' + String(handle.length),
    createdAt: '2026-12-14T01:00:00Z',
    lastAccessedAt: '2026-12-14T02:30:00Z',
    current,
  };
}

function problem(status: number, code: string, extra: Record<string, unknown> = {}) {
  return HttpResponse.json(
    { type: 'about:blank', title: 'Error', status, code, ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

function useBackend(): void {
  server.use(
    http.get(`${api}/auth/csrf`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${api}/auth/me`, () =>
      HttpResponse.json({
        id: 'me',
        email: 'me@congty.vn',
        systemAdmin: false,
        companies: [],
        scope: { wholeGroup: false, companies: {} },
      }),
    ),
    http.get(`${api}/companies`, () => HttpResponse.json([])),
    http.get(`${api}/auth/sessions`, () => HttpResponse.json(sessions)),
    http.delete(`${api}/auth/sessions/:handle`, ({ params }) => {
      ended.push(String(params.handle));
      sessions = sessions.filter((s) => s.handle !== params.handle);
      return new HttpResponse(null, { status: 204 });
    }),
    http.post(`${api}/auth/password`, async ({ request }) => {
      const body = (await request.json()) as { currentPassword: string; newPassword: string };
      sentPasswords.push(body);
      if (body.currentPassword !== CURRENT) {
        return problem(400, 'IDENTITY_WRONG_PASSWORD');
      }
      if (body.newPassword === '12345678910') {
        return problem(400, 'IDENTITY_WEAK_PASSWORD', { reason: 'COMMON' });
      }
      sessions = sessions.filter((s) => s.current);
      return new HttpResponse(null, { status: 204 });
    }),
  );
}

function renderSecurity(): void {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: ['/account/security'] });
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

function rowOf(text: string): HTMLElement {
  const row = screen.getByText(text).closest('tr');
  if (!row) throw new Error(`no row ${text}`);
  return row;
}

describe('SecurityPage', () => {
  it(
    'changePasswordStates: shows why a password is refused, then saves',
    async () => {
      sessions = [session('h-this', 'Chrome', true), session('h-phone', 'Safari')];
      useBackend();
      const user = userEvent.setup();
      renderSecurity();

      const current = await screen.findByLabelText('Mật khẩu hiện tại', {}, FIRST_LOAD);
      const next = screen.getByLabelText('Mật khẩu mới');
      const again = screen.getByLabelText('Nhập lại mật khẩu');
      const save = screen.getByRole('button', { name: 'Đổi mật khẩu' });

      await user.type(current, 'wrong-secret-1');
      await user.type(next, NEW_PASSWORD);
      await user.type(again, NEW_PASSWORD);
      await user.click(save);
      expect(await screen.findByText('Mật khẩu hiện tại không đúng')).toBeInTheDocument();

      await user.clear(current);
      await user.type(current, CURRENT);
      await user.clear(next);
      await user.type(next, '12345678910');
      await user.clear(again);
      await user.type(again, '12345678910');
      await user.click(save);
      expect(await screen.findByText(/quá phổ biến/)).toBeInTheDocument();

      await user.clear(next);
      await user.type(next, NEW_PASSWORD);
      await user.clear(again);
      await user.type(again, NEW_PASSWORD);
      await user.click(save);

      expect(await screen.findByText(/Đã đổi mật khẩu/)).toBeInTheDocument();
      expect(sentPasswords.at(-1)).toEqual({
        currentPassword: CURRENT,
        newPassword: NEW_PASSWORD,
      });
      // the other session is gone from the reloaded list
      await waitFor(() => {
        expect(screen.queryByText('Safari trên Windows')).not.toBeInTheDocument();
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'sessionList: marks this session and signs another one out after confirming',
    async () => {
      sessions = [
        session('h-this', 'Chrome', true),
        session('h-phone', 'Safari'),
        session('h-tab', 'Firefox'),
      ];
      useBackend();
      const user = userEvent.setup();
      renderSecurity();

      await screen.findByText('Safari trên Windows', {}, FIRST_LOAD);
      const mine = rowOf('Chrome trên Windows');
      expect(within(mine).getByText('Phiên này')).toBeInTheDocument();
      expect(within(mine).queryByRole('button', { name: 'Đăng xuất' })).not.toBeInTheDocument();

      await user.click(
        within(rowOf('Safari trên Windows')).getByRole('button', { name: 'Đăng xuất' }),
      );
      const dialog = await waitFor(() => {
        const found = screen
          .getAllByRole('dialog')
          .find((d) => d.textContent.includes('Đăng xuất phiên Safari'));
        if (!found) throw new Error('no dialog');
        return found;
      });
      await user.click(within(dialog).getByRole('button', { name: /Đăng xuất/ }));

      expect(await screen.findByText('Đã đăng xuất phiên')).toBeInTheDocument();
      expect(ended).toEqual(['h-phone']);
      await waitFor(() => {
        expect(screen.queryByText('Safari trên Windows')).not.toBeInTheDocument();
      });
      expect(screen.getByText('Firefox trên Windows')).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('sessionList: explains an empty list', async () => {
    sessions = [];
    useBackend();
    renderSecurity();

    expect(
      await screen.findByText('Không có phiên nào đang mở', {}, FIRST_LOAD),
    ).toBeInTheDocument();
  });
});
