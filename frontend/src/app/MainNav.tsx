import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink } from 'react-router';
import { useMe } from '../features/identity';

const LINK = 'text-sm text-text-muted hover:text-primary';
const ACTIVE = 'text-sm font-medium text-primary';

/** Main menu; organization links only for the system administrator (TASK-013 Q3). */
export function MainNav(): ReactElement | null {
  const { t } = useTranslation();
  const me = useMe();
  if (!me.data?.systemAdmin) {
    return null;
  }
  return (
    <nav aria-label={t('app.name')} className="flex items-center gap-4">
      <NavLink to="/to-chuc" end className={({ isActive }) => (isActive ? ACTIVE : LINK)}>
        {t('organization.nav.tree')}
      </NavLink>
      <NavLink to="/to-chuc/cong-ty" className={({ isActive }) => (isActive ? ACTIVE : LINK)}>
        {t('organization.nav.companies')}
      </NavLink>
    </nav>
  );
}
