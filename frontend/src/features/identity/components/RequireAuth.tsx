import { useQueryClient } from '@tanstack/react-query';
import { Skeleton } from 'antd';
import { useEffect, type ReactElement, type ReactNode } from 'react';
import { Navigate } from 'react-router';
import { onUnauthorized } from '../../../shared/api/client';
import { identityKeys, useMe } from '../api/useAuth';
import { paths } from '../../../shared/paths';

/**
 * Renders its children only with a session; otherwise goes to the login page (AC1). A 401 on any
 * later call — session ended, account locked (TASK-015 AC5) — also goes back to the login page.
 */
export function RequireAuth({ children }: { children: ReactNode }): ReactElement {
  const me = useMe();
  const queryClient = useQueryClient();
  useEffect(
    () =>
      onUnauthorized(() => {
        // Clear all cached domain queries alongside auth/me so a later login never sees stale state.
        void queryClient.cancelQueries().then(() => {
          queryClient.removeQueries({
            predicate: (query) =>
              query.queryKey[0] !== identityKeys.all[0] || query.queryKey[1] !== 'me',
          });
          queryClient.setQueryData(identityKeys.me(), null);
        });
      }),
    [queryClient],
  );
  if (me.isPending) {
    return <Skeleton active className="p-8" />;
  }
  if (!me.data) {
    return <Navigate to={paths.login} replace />;
  }
  return <>{children}</>;
}
