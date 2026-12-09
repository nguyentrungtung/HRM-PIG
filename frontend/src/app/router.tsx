import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';
import { AppLayout } from '../shared/ui/AppLayout';
import { NotFoundPage } from '../shared/ui/NotFoundPage';
import { RouteError } from '../shared/ui/RouteError';
import { HomePage } from './HomePage';

/** Feature routes are added here, lazy-loaded per feature (frontend.md §1). */
export const routes: RouteObject[] = [
  {
    path: '/',
    element: <AppLayout />,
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
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
