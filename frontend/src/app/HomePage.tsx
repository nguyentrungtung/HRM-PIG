import { Skeleton } from 'antd';
import { lazy, Suspense, useEffect, type ComponentType, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { can, useMe, type CurrentAccount } from '../features/identity/shell';
import { useWorkingCompany } from '../features/workspace';
import { paths } from '../shared/paths';

type ReportingLoader = () => Promise<{ HrDashboardPage: ComponentType }>;

const defaultReportingLoader: ReportingLoader = () => import('../features/reporting');
let reportingLoader: ReportingLoader = defaultReportingLoader;

/** Test seam for observing dashboard chunk prefetching without stubbing dynamic import. */
export function setReportingLoaderForTest(loader: ReportingLoader | undefined): void {
  reportingLoader = loader ?? defaultReportingLoader;
}

function loadHrDashboard(): Promise<{ HrDashboardPage: ComponentType }> {
  return reportingLoader();
}

const LazyHrDashboardPage = lazy(async () => {
  const mod = await loadHrDashboard();
  return { default: mod.HrDashboardPage };
});

function hasAnyReportsView(me: CurrentAccount | null | undefined): boolean {
  if (!me) {
    return false;
  }
  return me.systemAdmin || me.companies.some((c) => c.permissions.includes('REPORTS:VIEW'));
}

function canShowDashboard(
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
): boolean {
  if (!me) {
    return false;
  }
  if (me.systemAdmin || can(me, companyId, 'REPORTS:VIEW')) {
    return true;
  }
  return me.scope.wholeGroup && me.companies.some((c) => c.permissions.includes('REPORTS:VIEW'));
}

/** Home screen: shows HR dashboard for callers with REPORTS:VIEW, otherwise personal shortcuts. */
export function HomePage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const working = useWorkingCompany();
  const prefetch = hasAnyReportsView(me.data);

  useEffect(() => {
    if (prefetch) {
      void loadHrDashboard().catch(() => undefined);
    }
  }, [prefetch]);

  if (me.isPending || working.isPending) {
    return <Skeleton active paragraph={{ rows: 4 }} className="p-4 sm:p-6" />;
  }

  if (canShowDashboard(me.data, working.companyId)) {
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
