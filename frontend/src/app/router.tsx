import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';
import { AccountMenu, ActivatePage, LoginPage, RequireAuth } from '../features/identity';
import { AppLayout } from '../shared/ui/AppLayout';
import { NotFoundPage } from '../shared/ui/NotFoundPage';
import { RouteError } from '../shared/ui/RouteError';
import { HomePage } from './HomePage';
import { MainNav } from './MainNav';

/** Feature routes are added here, lazy-loaded per feature (frontend.md §1). */
export const routes: RouteObject[] = [
  { path: '/dang-nhap', element: <LoginPage />, errorElement: <RouteError /> },
  { path: '/kich-hoat', element: <ActivatePage />, errorElement: <RouteError /> },
  {
    path: '/',
    element: (
      <RequireAuth>
        <AppLayout headerExtra={<AccountMenu />} nav={<MainNav />} />
      </RequireAuth>
    ),
    errorElement: <RouteError />,
    children: [
      { index: true, element: <HomePage /> },
      {
        path: 'he-thong',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { SystemStatusPage } = await import('../features/system');
          return { Component: SystemStatusPage };
        },
      },
      {
        path: 'to-chuc',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { OrgTreePage } = await import('../features/organization');
          return { Component: OrgTreePage };
        },
      },
      {
        path: 'to-chuc/cong-ty',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { CompaniesPage } = await import('../features/organization');
          return { Component: CompaniesPage };
        },
      },
      {
        path: 'phan-quyen/vai-tro',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { RolesPage } = await import('../features/access');
          return { Component: RolesPage };
        },
      },
      {
        path: 'phan-quyen/tai-khoan',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { AccountsPage } = await import('../features/access');
          return { Component: AccountsPage };
        },
      },
      {
        path: 'nhan-su',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { EmployeesPage } = await import('../features/employee');
          return { Component: EmployeesPage };
        },
      },
      {
        path: 'nhan-su/moi',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { NewEmployeePage } = await import('../features/employee');
          return { Component: NewEmployeePage };
        },
      },
      {
        path: 'nhan-su/:id',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { EmployeePage } = await import('../features/employee');
          return { Component: EmployeePage };
        },
      },
      {
        path: 'ho-so-cua-toi',
        lazy: async (): Promise<{ Component: ComponentType }> => {
          const { MyProfilePage } = await import('../features/employee');
          return { Component: MyProfilePage };
        },
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
