import { Avatar, Button, Dropdown, Tooltip, type MenuProps } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { useLogout, useMe } from '../api/useAuth';
import { paths } from '../../../shared/paths';

/** Account menu of the header: e-mail, "my profile", account security and logout (AC6 of TASK-012, TASK-051 AC7). */
export function AccountMenu(): ReactElement | null {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const me = useMe();
  const logout = useLogout();
  if (!me.data) {
    return null;
  }
  const { email } = me.data;
  const items: MenuProps['items'] = [
    { key: 'mine', label: <Link to={paths.me}>{t('employee.nav.mine')}</Link> },
    {
      key: 'security',
      label: <Link to={paths.accountSecurity}>{t('identity.security.title')}</Link>,
    },
    { type: 'divider' },
    {
      key: 'logout',
      label: t('identity.logout'),
      disabled: logout.isPending,
      onClick: () => {
        logout.mutate(undefined, {
          onSettled: () => {
            void navigate(paths.login, { replace: true });
          },
        });
      },
    },
  ];
  return (
    // on small screens only the avatar shows: the tooltip tells whose account it is (AC10)
    <Tooltip title={email} placement="bottomLeft">
      <Dropdown menu={{ items }} trigger={['click']} placement="bottomRight">
        <Button type="text" className="flex min-w-0 items-center gap-2">
          <Avatar size="small" className="bg-primary" aria-hidden>
            {email.charAt(0).toUpperCase()}
          </Avatar>
          {/* name of the button; read aloud but not shown on small screens */}
          <span className="sr-only truncate text-sm text-text-muted sm:not-sr-only">{email}</span>
        </Button>
      </Dropdown>
    </Tooltip>
  );
}
