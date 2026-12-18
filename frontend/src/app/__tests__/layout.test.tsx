import { QueryClient } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import type { CurrentAccount } from '../../features/identity';
import { visibleMenu } from '../navigation';
import { AppProviders } from '../providers';
import { routes } from '../router';

const api = `${window.location.origin}/api/v1`;
const FLOW_TIMEOUT = 20_000;
const DESKTOP = 1280;

const COMPANY_ID = '0190f0d6-0000-7000-8000-0000000000c1';
const COMPANY = {
  id: COMPANY_ID,
  code: 'PIG',
  name: 'Công ty PIG',
  employeeCodePrefix: 'PIG',
  weeklyDaysOff: [7],
  approvalReminderHours: 24,
  version: 0,
};

/** The rights in the one company of these tests. */
function rights(permissions: string[]): CurrentAccount['companies'] {
  return [{ companyId: COMPANY_ID, permissions }];
}

function account(overrides: Partial<CurrentAccount> = {}): CurrentAccount {
  return {
    id: '0190f0d6-0000-7000-8000-000000000001',
    email: 'hr@example.com',
    systemAdmin: false,
    companies: rights(['EMPLOYEES:VIEW']),
    scope: { wholeGroup: false, companies: {} },
    ...overrides,
  };
}

let me: CurrentAccount = account();

const server = setupServer(
  http.get(`${api}/auth/me`, () => HttpResponse.json(me)),
  // pages under the layout load their own data; an empty answer is enough to render the frame
  http.get(`${api}/employees`, () =>
    HttpResponse.json({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
  ),
  http.get(`${api}/employees/:id`, () => new HttpResponse(null, { status: 404 })),
  http.get(`${api}/companies`, () => HttpResponse.json([COMPANY])),
  http.get(`${api}/companies/:id/units`, () => HttpResponse.json([])),
);

beforeAll(() => {
  server.listen();
});
afterEach(() => {
  server.resetHandlers();
  me = account();
  window.localStorage.clear();
  setViewport(DESKTOP);
});
afterAll(() => {
  server.close();
});

function setViewport(width: number): void {
  Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: width });
}

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const view = render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  );
  return { router, view };
}

/** The first lazy page of a test file can take over a second while the whole suite runs. */
const FIRST_LOAD = { timeout: 10_000 };

async function sidebar(): Promise<HTMLElement> {
  return screen.findByRole('navigation', { name: 'Menu chính' }, FIRST_LOAD);
}

function breadcrumb(): HTMLElement {
  return screen.getByRole('navigation', { name: 'Đường dẫn' });
}

describe('master layout', () => {
  it('shows sidebar, header, breadcrumb, content and footer on desktop', async () => {
    setViewport(DESKTOP);
    renderAt('/employees');

    const nav = await sidebar();
    expect(within(nav).getByRole('link', { name: 'Danh sách nhân sự' })).toHaveAttribute(
      'href',
      '/employees',
    );
    expect(within(nav).getByRole('menuitem', { name: 'Danh sách nhân sự' })).toHaveClass(
      'ant-menu-item-selected',
    );
    expect(screen.getByRole('banner')).toBeInTheDocument();
    expect(screen.getByRole('main')).toBeInTheDocument();
    expect(screen.getByRole('contentinfo')).toBeInTheDocument();
    expect(within(breadcrumb()).getByText('Nhân sự')).toBeInTheDocument();
  });

  it(
    'collapses the sidebar and remembers it',
    async () => {
      setViewport(DESKTOP);
      const user = userEvent.setup();
      const first = renderAt('/');
      await sidebar();

      await user.click(screen.getByRole('button', { name: 'Thu gọn menu' }));

      expect(await screen.findByRole('button', { name: 'Mở rộng menu' })).toBeInTheDocument();
      expect(window.localStorage.getItem('layout:sider-collapsed')).toBe('true');

      first.view.unmount();
      renderAt('/');
      expect(await screen.findByRole('button', { name: 'Mở rộng menu' })).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it('shows no menu before the session is known', async () => {
    server.use(
      http.get(`${api}/auth/me`, async () => {
        await delay(200);
        return HttpResponse.json(account({ companies: rights([]) }));
      }),
    );
    renderAt('/');

    // no frame and no permission-gated link may flash while /auth/me is loading
    expect(screen.queryByRole('navigation', { name: 'Menu chính' })).not.toBeInTheDocument();
    const nav = await sidebar();
    expect(within(nav).queryByRole('link', { name: 'Danh sách nhân sự' })).not.toBeInTheDocument();
  });

  it('treats an unknown stored value as expanded', async () => {
    window.localStorage.setItem('layout:sider-collapsed', 'abc');
    renderAt('/');

    expect(await screen.findByRole('button', { name: 'Thu gọn menu' })).toBeInTheDocument();
  });

  it.each([
    [639, 'mobile'],
    [640, 'collapsed'],
    [800, 'collapsed'],
    [1023, 'collapsed'],
    [1024, 'open'],
  ] as const)('at %i px the menu is %s', async (width, state) => {
    setViewport(width);
    renderAt('/');

    const name = { mobile: 'Mở menu', collapsed: 'Mở rộng menu', open: 'Thu gọn menu' }[state];
    expect(await screen.findByRole('button', { name })).toBeInTheDocument();
  });

  it(
    'names a collapsed menu item on hover',
    async () => {
      window.localStorage.setItem('layout:sider-collapsed', 'true');
      const user = userEvent.setup();
      renderAt('/employees');

      const nav = await sidebar();
      await user.hover(within(nav).getByRole('link', { name: 'Trang chủ' }));
      expect(await screen.findByRole('tooltip', { name: 'Trang chủ' })).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );

  it(
    'opens the menu in a drawer on mobile and closes it after navigating',
    async () => {
      setViewport(360);
      const user = userEvent.setup();
      const { router } = renderAt('/');

      await screen.findByRole('main');
      expect(screen.queryByRole('navigation', { name: 'Menu chính' })).not.toBeInTheDocument();

      await user.click(screen.getByRole('button', { name: 'Mở menu' }));
      const drawer = await screen.findByRole('dialog');
      // only the group of the current page is open (TASK-056 AC5): open "Cá nhân" first
      await user.click(within(drawer).getByRole('menuitem', { name: /Cá nhân/ }));
      await user.click(await within(drawer).findByRole('link', { name: 'Hồ sơ của tôi' }));

      await waitFor(() => {
        expect(router.state.location.pathname).toBe('/me');
      });
      await waitFor(() => {
        expect(screen.queryByRole('navigation', { name: 'Menu chính' })).not.toBeInTheDocument();
      });
    },
    FLOW_TIMEOUT,
  );

  it(
    'closes the drawer when the route changes some other way (Back)',
    async () => {
      setViewport(360);
      const user = userEvent.setup();
      const { router } = renderAt('/');
      await screen.findByRole('main');

      await user.click(screen.getByRole('button', { name: 'Mở menu' }));
      expect(await screen.findByRole('navigation', { name: 'Menu chính' })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'Mở menu' })).toHaveAttribute(
        'aria-expanded',
        'true',
      );

      await router.navigate('/me');

      await waitFor(() => {
        expect(screen.queryByRole('navigation', { name: 'Menu chính' })).not.toBeInTheDocument();
      });
    },
    FLOW_TIMEOUT,
  );

  it('builds the breadcrumb from the matched routes', async () => {
    renderAt('/employees/0190f0d6-0000-7000-8000-0000000000e1');

    await sidebar();
    const trail = breadcrumb();
    expect(within(trail).getByRole('link', { name: 'Trang chủ' })).toHaveAttribute('href', '/');
    expect(within(trail).getByRole('link', { name: 'Nhân sự' })).toHaveAttribute(
      'href',
      '/employees',
    );
    expect(within(trail).getByText('Hồ sơ nhân viên')).toHaveAttribute('aria-current', 'page');
  });

  it('shows a not-found crumb and keeps static routes before params', async () => {
    const lost = renderAt('/khong-ton-tai');
    await sidebar();
    expect(within(breadcrumb()).getByText('Không tìm thấy trang')).toHaveAttribute(
      'aria-current',
      'page',
    );
    lost.view.unmount();

    me = account({ companies: rights(['EMPLOYEES:VIEW', 'EMPLOYEES:CREATE']) });
    renderAt('/employees/new');
    await sidebar();
    expect(within(breadcrumb()).getByText('Thêm hồ sơ')).toHaveAttribute('aria-current', 'page');
  });

  it('opens only the group of the current page', async () => {
    me = account({ systemAdmin: true });
    const home = renderAt('/');
    let nav = await sidebar();

    expect(within(nav).getByRole('menuitem', { name: /Trang chủ/ })).toHaveClass(
      'ant-menu-item-selected',
    );
    expect(within(nav).queryAllByRole('menuitem', { expanded: true })).toEqual([]);
    home.view.unmount();

    renderAt('/companies');
    nav = await sidebar();
    expect(
      within(nav)
        .getAllByRole('menuitem', { expanded: true })
        .map((group) => group.textContent),
    ).toEqual(['Tổ chức']);
  });

  it('the collapsed menu opens no sub-menu by itself', async () => {
    me = account({ systemAdmin: true });
    window.localStorage.setItem('layout:sider-collapsed', 'true');
    renderAt('/companies');

    await sidebar();
    await screen.findByRole('button', { name: 'Mở rộng menu' });
    expect(document.querySelector('.ant-menu-submenu-popup')).toBeNull();
  });

  it('shows year and app version in the footer', async () => {
    renderAt('/');

    const footer = await screen.findByRole('contentinfo');
    expect(footer).toHaveTextContent(`© ${String(new Date().getFullYear())} HRM-PIG`);
    expect(footer).toHaveTextContent(`v${import.meta.env.VITE_APP_VERSION}`);
  });

  it(
    'gives every icon-only button a label and tooltip',
    async () => {
      const user = userEvent.setup();
      renderAt('/');
      await sidebar();

      const toggle = screen.getByRole('button', { name: 'Thu gọn menu' });
      await user.hover(toggle);
      expect(await screen.findByRole('tooltip')).toHaveTextContent('Thu gọn menu');

      const iconOnly = screen
        .getAllByRole('button')
        .filter((button) => button.textContent.trim() === '');
      for (const button of iconOnly) {
        expect(button).toHaveAccessibleName();
      }
    },
    FLOW_TIMEOUT,
  );

  it(
    'opens the account menu with my profile and logout',
    async () => {
      const user = userEvent.setup();
      renderAt('/');

      await user.click(await screen.findByRole('button', { name: /hr@example\.com/ }));

      const logout = await screen.findByRole('menuitem', { name: 'Đăng xuất' });
      const accountMenu = logout.closest<HTMLElement>('[role="menu"]');
      expect(accountMenu).not.toBeNull();
      // the sidebar has the same link; this one belongs to the account menu
      expect(
        within(accountMenu ?? document.body).getByRole('menuitem', { name: 'Hồ sơ của tôi' }),
      ).toBeInTheDocument();
    },
    FLOW_TIMEOUT,
  );
});

describe('visibleMenu', () => {
  const labels = (forMe: CurrentAccount | null): string[] =>
    visibleMenu(forMe, COMPANY_ID).flatMap((entry) =>
      'items' in entry ? entry.items.map((item) => item.to) : [entry.to],
    );

  it('filters menu items by authority and drops empty groups', () => {
    const none = account({ companies: rights([]) });
    expect(labels(none)).toEqual([
      '/',
      '/me',
      '/my-attendance',
      '/my-timesheets',
      '/my-payslips',
      '/my-assets',
      '/announcements',
      '/library-documents',
      '/directory',
      '/org-chart',
    ]);
    expect(visibleMenu(none, COMPANY_ID).map((entry) => entry.key)).toEqual([
      'home',
      'personal',
      'office',
      'organization',
    ]);

    expect(labels(account({ companies: rights(['USERS:VIEW']) }))).toEqual([
      '/',
      '/me',
      '/my-attendance',
      '/my-timesheets',
      '/my-payslips',
      '/my-assets',
      '/announcements',
      '/library-documents',
      '/directory',
      '/org-chart',
      '/roles',
      '/accounts',
    ]);

    expect(labels(account({ companies: rights(['ASSETS:CREATE']) }))).toContain(
      '/employees/imports',
    );
    expect(labels(account({ companies: rights(['PAYROLL:CREATE', 'SENSITIVE:VIEW']) }))).toContain(
      '/employees/imports',
    );
    expect(labels(account({ companies: rights(['PAYROLL:CREATE']) }))).not.toContain(
      '/employees/imports',
    );

    expect(labels(account({ systemAdmin: true, companies: [] }))).toEqual([
      '/',
      '/me',
      '/my-attendance',
      '/my-timesheets',
      '/my-payslips',
      '/my-assets',
      '/announcements',
      '/employees',
      '/employees/imports',
      '/employees/custom-fields',
      '/contracts/expiring',
      '/documents/expiring',
      '/checklists',
      '/onboarding-templates',
      '/requests',
      '/requests/pending-approval',
      '/delegations',
      '/request-types',
      '/shifts',
      '/attendance-imports',
      '/timesheets',
      '/leave-balances',
      '/payroll-runs',
      '/payroll-formula-sets',
      '/payroll-formula-sets/dry-run',
      '/payroll-tax-tables',
      '/assets',
      '/advances',
      '/calendar',
      '/library-documents',
      '/correspondence/incoming',
      '/correspondence/outgoing',
      '/correspondence/registers',
      '/meeting-rooms',
      '/directory',
      '/org-chart',
      '/units',
      '/companies',
      '/roles',
      '/accounts',
      '/reports/headcount',
      '/audit-logs',
      '/system-status',
    ]);
  });

  it('shows only self-service links for default employee and unlocks menus dynamically when permissions are granted', () => {
    const defaultEmployeePerms = [
      'REQUESTS:VIEW',
      'REQUESTS:CREATE',
      'ANNOUNCEMENTS:VIEW',
      'ORGANIZATION:VIEW',
      'ADVANCES:VIEW',
      'ADVANCES:CREATE',
      'CALENDAR:VIEW',
    ];
    const selfScope = {
      wholeGroup: false,
      companies: { [COMPANY_ID]: { wholeCompany: false, unitIds: [], self: true } },
    };
    const staff = account({ companies: rights(defaultEmployeePerms), scope: selfScope });

    expect(visibleMenu(staff, COMPANY_ID).map((entry) => entry.key)).toEqual([
      'home',
      'personal',
      'requests',
      'office',
      'organization',
    ]);
    expect(labels(staff)).toEqual([
      '/',
      '/me',
      '/my-attendance',
      '/my-timesheets',
      '/my-payslips',
      '/my-assets',
      '/announcements',
      '/requests',
      '/advances',
      '/calendar',
      '/library-documents',
      '/meeting-rooms',
      '/directory',
      '/org-chart',
    ]);

    // Read-only REQUESTS:VIEW also keeps /requests visible; removing both hides it
    expect(labels(account({ companies: rights(['REQUESTS:VIEW']), scope: selfScope }))).toContain(
      '/requests',
    );
    expect(labels(account({ companies: rights([]), scope: selfScope }))).not.toContain('/requests');

    // Granting additional rights onto the same SELF-scoped employee unlocks matching menus dynamically
    const granted = account({
      companies: rights([
        ...defaultEmployeePerms,
        'EMPLOYEES:VIEW',
        'ATTENDANCE:VIEW',
        'DOCUMENTS:VIEW',
        'ONBOARDING:VIEW',
        'CORRESPONDENCE:VIEW',
      ]),
      scope: selfScope,
    });
    expect(labels(granted)).toEqual(
      expect.arrayContaining([
        '/employees',
        '/contracts/expiring',
        '/documents/expiring',
        '/checklists',
        '/shifts',
        '/attendance-imports',
        '/leave-balances',
        '/correspondence/incoming',
        '/correspondence/outgoing',
        '/correspondence/registers',
      ]),
    );
  });

  it('ignores rights held in another company', () => {
    const elsewhere = account({ companies: [{ companyId: 'other', permissions: ['USERS:VIEW'] }] });
    expect(labels(elsewhere)).toEqual([
      '/',
      '/me',
      '/my-attendance',
      '/my-timesheets',
      '/my-payslips',
      '/my-assets',
      '/announcements',
      '/library-documents',
      '/directory',
      '/org-chart',
    ]);
  });

  it('shows only public entries without a session', () => {
    expect(labels(null)).toEqual([
      '/',
      '/me',
      '/my-attendance',
      '/my-timesheets',
      '/my-payslips',
      '/my-assets',
      '/announcements',
      '/library-documents',
      '/directory',
      '/org-chart',
    ]);
  });
});
