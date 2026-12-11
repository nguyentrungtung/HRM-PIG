import type { ComponentType } from 'react';
import { Navigate, type RouteObject } from 'react-router';
import { AccountMenu, ActivatePage, LoginPage, RequireAuth } from '../features/identity';
import { AppLayout } from '../shared/ui/AppLayout';
import { ColorModeButton } from './ColorModeButton';
import { NotFoundPage } from '../shared/ui/NotFoundPage';
import { RouteError } from '../shared/ui/RouteError';
import { HomePage } from './HomePage';
import { SideMenu } from './SideMenu';

type Lazy = () => Promise<{ Component: ComponentType }>;

/**
 * Feature routes, lazy-loaded per feature (frontend.md §1). `handle.crumb` is the i18n key of the route's
 * breadcrumb label (TASK-051); a new page also gets a link in navigation.ts.
 */
const page = {
  systemStatus: (async () => ({
    Component: (await import('../features/system')).SystemStatusPage,
  })) satisfies Lazy,
  orgTree: (async () => ({
    Component: (await import('../features/organization')).OrgTreePage,
  })) satisfies Lazy,
  companies: (async () => ({
    Component: (await import('../features/organization')).CompaniesPage,
  })) satisfies Lazy,
  roles: (async () => ({
    Component: (await import('../features/access')).RolesPage,
  })) satisfies Lazy,
  accounts: (async () => ({
    Component: (await import('../features/access')).AccountsPage,
  })) satisfies Lazy,
  employees: (async () => ({
    Component: (await import('../features/employee')).EmployeesPage,
  })) satisfies Lazy,
  newEmployee: (async () => ({
    Component: (await import('../features/employee')).NewEmployeePage,
  })) satisfies Lazy,
  employee: (async () => ({
    Component: (await import('../features/employee')).EmployeePage,
  })) satisfies Lazy,
  myProfile: (async () => ({
    Component: (await import('../features/employee')).MyProfilePage,
  })) satisfies Lazy,
};

export const routes: RouteObject[] = [
  { path: '/dang-nhap', element: <LoginPage />, errorElement: <RouteError /> },
  { path: '/kich-hoat', element: <ActivatePage />, errorElement: <RouteError /> },
  {
    path: '/',
    element: (
      <RequireAuth>
        <AppLayout
          account={<AccountMenu />}
          actions={<ColorModeButton />}
          renderMenu={(onNavigate) => <SideMenu onNavigate={onNavigate} />}
        />
      </RequireAuth>
    ),
    errorElement: <RouteError />,
    handle: { crumb: 'layout.home' },
    children: [
      { index: true, element: <HomePage /> },
      { path: 'he-thong', lazy: page.systemStatus, handle: { crumb: 'layout.items.systemStatus' } },
      {
        path: 'to-chuc',
        handle: { crumb: 'layout.groups.organization' },
        children: [
          { index: true, lazy: page.orgTree },
          {
            path: 'cong-ty',
            lazy: page.companies,
            handle: { crumb: 'organization.nav.companies' },
          },
        ],
      },
      {
        path: 'phan-quyen',
        handle: { crumb: 'layout.groups.access' },
        children: [
          { index: true, element: <Navigate to="vai-tro" replace /> },
          { path: 'vai-tro', lazy: page.roles, handle: { crumb: 'access.nav.roles' } },
          { path: 'tai-khoan', lazy: page.accounts, handle: { crumb: 'access.nav.accounts' } },
        ],
      },
      {
        path: 'nhan-su',
        handle: { crumb: 'employee.nav.list' },
        children: [
          { index: true, lazy: page.employees },
          { path: 'moi', lazy: page.newEmployee, handle: { crumb: 'employee.list.add' } },
          { path: ':id', lazy: page.employee, handle: { crumb: 'layout.crumbs.employee' } },
        ],
      },
      { path: 'ho-so-cua-toi', lazy: page.myProfile, handle: { crumb: 'employee.nav.mine' } },
      { path: '*', element: <NotFoundPage />, handle: { crumb: 'common.notFound.title' } },
    ],
  },
];
