import { Button } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { useLogout, useMe } from '../api/useAuth';

/** E-mail of the logged-in account and the logout button (AC6). */
export function AccountMenu(): ReactElement | null {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const me = useMe();
  const logout = useLogout();
  if (!me.data) {
    return null;
  }
  return (
    <div className="flex items-center gap-3">
      <span className="text-sm break-all text-text-muted">{me.data.email}</span>
      <Button
        size="small"
        loading={logout.isPending}
        onClick={() => {
          logout.mutate(undefined, {
            onSettled: () => {
              void navigate('/dang-nhap', { replace: true });
            },
          });
        }}
      >
        {t('identity.logout')}
      </Button>
    </div>
  );
}
