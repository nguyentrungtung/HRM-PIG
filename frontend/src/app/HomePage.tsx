import { Skeleton } from 'antd';
import { lazy, Suspense, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { can, useMe } from '../features/identity';
import { useWorkingCompany } from '../features/workspace';
import { paths } from '../shared/paths';

const LazyHrDashboardPage = lazy(async () => {
  const mod = await import('../features/reporting');
  return { default: mod.HrDashboardPage };
});

/** Home screen: shows HR dashboard for callers with REPORTS:VIEW, otherwise personal shortcuts. */
export function HomePage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const working = useWorkingCompany();

  if (me.isPending || working.isPending) {
    return <Skeleton active paragraph={{ rows: 4 }} className="p-4 sm:p-6" />;
  }

  const canDashboard =
    me.data?.systemAdmin === true ||
    can(me.data, working.companyId, 'REPORTS:VIEW') ||
    (me.data?.scope.wholeGroup === true &&
      me.data.companies.some((c) => c.permissions.includes('REPORTS:VIEW')));

  if (canDashboard) {
    return (
      <Suspense fallback={<Skeleton active paragraph={{ rows: 6 }} className="p-4 sm:p-6" />}>
        <LazyHrDashboardPage />
      </Suspense>
    );
  }

  return (
    <div className="p-4 sm:p-6">
      <h1 className="text-2xl font-semibold text-text">{t('home.title')}</h1>
      <p className="mt-1 text-sm text-text-muted">{t('home.subtitle')}</p>
      <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-3">
        <Link
          to={paths.me}
          className="rounded-md border border-border bg-surface p-4 font-medium text-link hover:underline"
        >
          {t('home.shortcuts.profile')}
        </Link>
        <Link
          to={paths.myAttendance}
          className="rounded-md border border-border bg-surface p-4 font-medium text-link hover:underline"
        >
          {t('home.shortcuts.attendance')}
        </Link>
        <Link
          to={paths.directory}
          className="rounded-md border border-border bg-surface p-4 font-medium text-link hover:underline"
        >
          {t('home.shortcuts.directory')}
        </Link>
      </div>
    </div>
  );
}
