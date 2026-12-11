import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import type { CurrentAccount } from '../../features/identity';
import { AppProviders } from '../providers';
import { routes } from '../router';

const api = `${window.location.origin}/api/v1`;
const FLOW_TIMEOUT = 20_000;
/** The first lazy page of a test file can take over a second while the whole suite runs. */
const FIRST_LOAD = { timeout: 10_000 };
const LABEL = 'Công ty đang làm việc';

function company(id: string, name: string) {
  return {
    id,
    code: id.toUpperCase(),
    name,
    employeeCodePrefix: id.toUpperCase(),
    weeklyDaysOff: [7],
    approvalReminderHours: 24,
    version: 0,
  };
}

const PIG = company('pig', 'Công ty PIG');
const FEED = company('feed', 'Công ty FEED');
const OTHER = company('other', 'Công ty khác');

function account(companies: CurrentAccount['companies']): CurrentAccount {
  return {
    id: 'acc-1',
    email: 'hr@example.com',
    systemAdmin: false,
    companies,
    scope: { wholeGroup: false, companies: {} },
  };
}

/** HR in PIG (may add records), viewer in FEED. */
const BOTH = account([
  { companyId: PIG.id, permissions: ['EMPLOYEES:CREATE', 'EMPLOYEES:VIEW'] },
  { companyId: FEED.id, permissions: ['EMPLOYEES:VIEW'] },
]);

let me: CurrentAccount = BOTH;
const listedFor: (string | null)[] = [];

const server = setupServer(
  http.get(`${api}/auth/me`, () => HttpResponse.json(me)),
  // the caller sees every company of the group (RLS GROUP scope); only those with a role may be worked in
  http.get(`${api}/companies`, () => HttpResponse.json([FEED, OTHER, PIG])),
  http.get(`${api}/companies/:id/units`, () => HttpResponse.json([])),
  http.get(`${api}/employees`, ({ request }) => {
    listedFor.push(new URL(request.url).searchParams.get('companyId'));
    return HttpResponse.json({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  }),
);

beforeAll(() => {
  server.listen();
});
afterEach(() => {
  server.resetHandlers();
  me = BOTH;
  listedFor.length = 0;
  window.localStorage.clear();
});
afterAll(() => {
  server.close();
});

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
}

async function switcher(): Promise<HTMLElement> {
  return screen.findByRole('combobox', { name: LABEL }, FIRST_LOAD);
}

/** The company shown in the switcher. */
function shown(box: HTMLElement): string {
  const select = box.closest('.ant-select');
  return select?.querySelector('.ant-select-content')?.textContent ?? '';
}

async function pick(user: UserEvent, name: string): Promise<void> {
  await user.click(await switcher());
  const options = await screen.findAllByTitle(name);
  const last = options.at(-1);
  if (!last) {
    throw new Error(`no option ${name}`);
  }
  await user.click(last);
}

describe('working company', () => {
  it('lists the companies the account works in', async () => {
    const user = userEvent.setup();
    renderAt('/');
    await user.click(await switcher());

    const list = await screen.findByRole('listbox');
    expect(
      within(list)
        .getAllByRole('option')
        .map((o) => o.textContent),
    ).toEqual(['Công ty FEED', 'Công ty PIG']);
  });

  it('shows the only company as text', async () => {
    me = account([{ companyId: PIG.id, permissions: [] }]);
    renderAt('/');

    expect(await screen.findByText('Công ty PIG', {}, FIRST_LOAD)).toBeInTheDocument();
    expect(screen.queryByRole('combobox', { name: LABEL })).not.toBeInTheDocument();
  });

  it('lets the system administrator work in every company', async () => {
    me = { ...account([]), systemAdmin: true };
    const user = userEvent.setup();
    renderAt('/');
    await user.click(await switcher());

    const list = await screen.findByRole('listbox');
    expect(within(list).getAllByRole('option')).toHaveLength(3);
  });

  it(
    'follows the rights in the working company',
    async () => {
      window.localStorage.setItem('workspace:company:acc-1', PIG.id);
      const user = userEvent.setup();
      renderAt('/employees');
      expect(
        await screen.findByRole('button', { name: 'Thêm hồ sơ' }, FIRST_LOAD),
      ).toBeInTheDocument();

      await pick(user, 'Công ty FEED');
      await waitFor(() => {
        expect(screen.queryByRole('button', { name: 'Thêm hồ sơ' })).not.toBeInTheDocument();
      });
      await waitFor(() => {
        expect(listedFor.at(-1)).toBe(FEED.id);
      });

      await pick(user, 'Công ty PIG');
      expect(await screen.findByRole('button', { name: 'Thêm hồ sơ' })).toBeInTheDocument();
      expect(listedFor).not.toContain(null);
    },
    FLOW_TIMEOUT,
  );

  it(
    'remembers the chosen company',
    async () => {
      const user = userEvent.setup();
      const first = renderAt('/');
      await pick(user, 'Công ty PIG');
      await waitFor(async () => {
        expect(shown(await switcher())).toBe('Công ty PIG');
      });
      first.unmount();

      renderAt('/');
      await waitFor(async () => {
        expect(shown(await switcher())).toBe('Công ty PIG');
      });
    },
    FLOW_TIMEOUT,
  );

  it('falls back to the first company', async () => {
    window.localStorage.setItem('workspace:company:acc-1', OTHER.id);
    renderAt('/');

    await waitFor(async () => {
      expect(shown(await switcher())).toBe('Công ty FEED');
    });
  });
});
