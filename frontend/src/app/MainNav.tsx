import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink } from 'react-router';
import { can, useMe } from '../features/identity';

const LINK = 'text-sm text-text-muted hover:text-primary';
const ACTIVE = 'text-sm font-medium text-primary';

interface MenuItem {
  to: string;
  label: string;
  /** Authority needed to see the link; the system administrator sees everything. */
  authority: string;
}

const ITEMS: readonly MenuItem[] = [
  { to: '/to-chuc', label: 'organization.nav.tree', authority: 'ROLE_SYSTEM_ADMIN' },
  { to: '/to-chuc/cong-ty', label: 'organization.nav.companies', authority: 'ROLE_SYSTEM_ADMIN' },
  { to: '/phan-quyen/vai-tro', label: 'access.nav.roles', authority: 'USERS:VIEW' },
  { to: '/phan-quyen/tai-khoan', label: 'access.nav.accounts', authority: 'USERS:VIEW' },
];

/** Main menu by the caller's permissions (TASK-015); hides links only — the backend enforces. */
export function MainNav(): ReactElement | null {
  const { t } = useTranslation();
  const me = useMe();
  const items = ITEMS.filter((item) => can(me.data, item.authority));
  if (items.length === 0) {
    return null;
  }
  return (
    <nav aria-label={t('app.name')} className="flex flex-wrap items-center gap-4">
      {items.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          end
          className={({ isActive }) => (isActive ? ACTIVE : LINK)}
        >
          {t(item.label)}
        </NavLink>
      ))}
    </nav>
  );
}
