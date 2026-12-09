import { Skeleton } from 'antd';
import type { ReactElement, ReactNode } from 'react';
import { Navigate } from 'react-router';
import { useMe } from '../api/useAuth';

/** Renders its children only with a session; otherwise goes to the login page (AC1). */
export function RequireAuth({ children }: { children: ReactNode }): ReactElement {
  const me = useMe();
  if (me.isPending) {
    return <Skeleton active className="p-8" />;
  }
  if (!me.data) {
    return <Navigate to="/dang-nhap" replace />;
  }
  return <>{children}</>;
}
