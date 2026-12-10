import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink } from 'react-router';
import { can, useMe } from '../features/identity';

const LINK = 'text-sm text-text-muted hover:text-primary';
const ACTIVE = 'text-sm font-medium text-primary';

interface MenuItem {
  to: string;
  label: string;
  /** Authority needed to see the link (none: everyone); the system administrator sees everything. */
  authority?: string;
}

const ITEMS: readonly MenuItem[] = [
  { to: '/ho-so-cua-toi', label: 'employee.nav.mine' },
  { to: '/nhan-su', label: 'employee.nav.list', authority: 'EMPLOYEES:VIEW' },
  { to: '/to-chuc', label: 'organization.nav.tree', authority: 'ROLE_SYSTEM_ADMIN' },
  { to: '/to-chuc/cong-ty', label: 'organization.nav.companies', authority: 'ROLE_SYSTEM_ADMIN' },
  { to: '/phan-quyen/vai-tro', label: 'access.nav.roles', authority: 'USERS:VIEW' },
  { to: '/phan-quyen/tai-khoan', label: 'access.nav.accounts', authority: 'USERS:VIEW' },
];

/** Main menu by the caller's permissions (TASK-015); hides links only — the backend enforces. */
export function MainNav(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const items = ITEMS.filter(
    (item) => item.authority === undefined || can(me.data, item.authority),
  );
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
