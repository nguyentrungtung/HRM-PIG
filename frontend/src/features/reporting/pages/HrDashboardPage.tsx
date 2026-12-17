import { Alert, Button, Empty, Skeleton } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { can, useMe, type CurrentAccount } from '../../identity';
import { useUnits } from '../../organization';
import { useWorkingCompany } from '../../workspace';
import { reportingErrorKey } from '../api/errors';
import { useHrDashboard, type HrDashboardResponse } from '../api/useReporting';
import { DashboardKpiCards } from '../components/DashboardKpiCards';
import { DashboardStructureSection } from '../components/DashboardStructureSection';
import { DashboardToolbar } from '../components/DashboardToolbar';
import { DashboardTrendChart } from '../components/DashboardTrendChart';
import { DashboardWidgetsSection } from '../components/DashboardWidgetsSection';
import { ForbiddenReportingView } from '../components/ForbiddenReportingView';

interface DashboardPermissions {
  canViewReports: boolean;
  canViewEmployees: boolean;
  canCreateEmployees: boolean;
  canViewDocuments: boolean;
  canViewRequests: boolean;
  canApproveRequests: boolean;
}

function canViewReports(
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
): boolean {
  if (!me) return false;
  if (me.systemAdmin) return true;
  if (me.scope.wholeGroup && me.companies.some((c) => c.permissions.includes('REPORTS:VIEW'))) {
    return true;
  }
  return can(me, companyId, 'REPORTS:VIEW');
}

function hasPermission(
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
  wholeGroupMode: boolean,
  authority: string,
): boolean {
  if (!me) return false;
  if (me.systemAdmin) return true;
  return wholeGroupMode
    ? me.companies.some((c) => c.permissions.includes(authority))
    : can(me, companyId, authority);
}

function resolvePermissions(
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
  wholeGroupMode: boolean,
): DashboardPermissions {
  return {
    canViewReports: canViewReports(me, companyId),
    canViewEmployees: hasPermission(me, companyId, wholeGroupMode, 'EMPLOYEES:VIEW'),
    canCreateEmployees: hasPermission(me, companyId, wholeGroupMode, 'EMPLOYEES:CREATE'),
    canViewDocuments: hasPermission(me, companyId, wholeGroupMode, 'DOCUMENTS:VIEW'),
    canViewRequests: hasPermission(me, companyId, wholeGroupMode, 'REQUESTS:VIEW'),
    canApproveRequests: hasPermission(me, companyId, wholeGroupMode, 'REQUESTS:APPROVE'),
  };
}

function isDashboardEmpty(data: HrDashboardResponse): boolean {
  const { kpis, expiringContracts, expiringDocuments, birthdays, pendingRequests } = data;
  const zeroHeadcount =
    kpis.opening === 0 && kpis.joined === 0 && kpis.left === 0 && kpis.closing === 0;
  const zeroWidgets =
    expiringContracts.totalCount === 0 &&
    expiringDocuments.totalCount === 0 &&
    birthdays.totalCount === 0 &&
    pendingRequests.totalCount === 0;
  return zeroHeadcount && zeroWidgets;
}

function useDashboardFilters(
  me: CurrentAccount | null | undefined,
  workingCompanyId: string | undefined,
) {
  const [monthValue, setMonthValue] = useState<Dayjs>(() => dayjs());
  const [wholeGroupMode, setWholeGroupMode] = useState(false);
  const [unitSelection, setUnitSelection] = useState<{
    companyId: string | undefined;
    unitId: string | undefined;
  }>({ companyId: undefined, unitId: undefined });

  const showGroupToggle = me?.systemAdmin === true || me?.scope.wholeGroup === true;
  const effectiveWholeGroup = showGroupToggle && wholeGroupMode;
  const activeCompanyId = effectiveWholeGroup ? undefined : workingCompanyId;
  const activeUnitId =
    !effectiveWholeGroup && unitSelection.companyId === activeCompanyId
      ? unitSelection.unitId
      : undefined;

  return {
    monthValue,
    setMonthValue,
    showGroupToggle,
    effectiveWholeGroup,
    activeCompanyId,
    activeUnitId,
    onUnitChange: (nextUnitId: string | undefined) => {
      setUnitSelection({ companyId: activeCompanyId, unitId: nextUnitId });
    },
    onToggleWholeGroup: () => {
      setWholeGroupMode((prev) => !prev);
      setUnitSelection({ companyId: undefined, unitId: undefined });
    },
    resetFilters: () => {
      setMonthValue(dayjs());
      setUnitSelection({ companyId: activeCompanyId, unitId: undefined });
      setWholeGroupMode(false);
    },
  };
}

function DashboardLoadingGrid(): ReactElement {
  return (
    <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
      <Skeleton active paragraph={{ rows: 2 }} />
      <Skeleton active paragraph={{ rows: 2 }} />
      <Skeleton active paragraph={{ rows: 2 }} />
      <Skeleton active paragraph={{ rows: 2 }} />
    </div>
  );
}

function DashboardBody({
  isPending,
  data,
  companyId,
  perms,
  onResetFilters,
}: {
  isPending: boolean;
  data: HrDashboardResponse | undefined;
  companyId: string | undefined;
  perms: DashboardPermissions;
  onResetFilters: () => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (isPending) {
    return <DashboardLoadingGrid />;
  }
  if (!data) return null;
  if (isDashboardEmpty(data)) {
    return (
      <div className="rounded-md border border-border bg-surface p-8 text-center">
        <Empty description={t('reporting.dashboard.empty')}>
          {perms.canCreateEmployees ? (
            <Link to={paths.newEmployee}>
              <Button type="primary">{t('reporting.dashboard.emptyActionAddEmployee')}</Button>
            </Link>
          ) : (
            <Button onClick={onResetFilters}>
              {t('reporting.dashboard.emptyActionResetFilter')}
            </Button>
          )}
        </Empty>
      </div>
    );
  }
  return (
    <>
      <DashboardKpiCards
        kpis={data.kpis}
        canViewEmployees={perms.canViewEmployees}
        canViewReports
      />
      <DashboardTrendChart points={data.monthlyTrend} />
      <DashboardStructureSection data={data} companyId={companyId} />
      <DashboardWidgetsSection
        data={data}
        canViewEmployees={perms.canViewEmployees}
        canViewDocuments={perms.canViewDocuments}
        canViewRequests={perms.canViewRequests}
        canApproveRequests={perms.canApproveRequests}
      />
    </>
  );
}

function useDashboardQueryState() {
  const me = useMe();
  const working = useWorkingCompany();
  const filters = useDashboardFilters(me.data, working.companyId);
  const perms = resolvePermissions(me.data, working.companyId, filters.effectiveWholeGroup);
  const ready = !me.isPending && !working.isPending;
  const enabled = ready && perms.canViewReports;
  const unitsQuery = useUnits(enabled ? filters.activeCompanyId : undefined);
  const dashboardQuery = useHrDashboard(
    {
      month: filters.monthValue.format('YYYY-MM'),
      companyId: filters.activeCompanyId,
      unitId: filters.activeUnitId,
    },
    enabled,
  );
  return { me: me.data, ready, filters, perms, units: unitsQuery.data ?? [], dashboardQuery };
}

/** Scoped HR overview dashboard at `/` and `/reports/dashboard` (US-48, UC-29). */
export function HrDashboardPage(): ReactElement {
  const { t } = useTranslation();
  const { me, ready, filters, perms, units, dashboardQuery } = useDashboardQueryState();

  if (!ready) {
    return <Skeleton active paragraph={{ rows: 6 }} className="p-4 sm:p-6" />;
  }
  if (!perms.canViewReports) {
    return <ForbiddenReportingView titleKey="reporting.dashboard.title" />;
  }

  return (
    <div className="p-4 sm:p-6">
      <DashboardToolbar
        scope={dashboardQuery.data?.scope}
        monthValue={filters.monthValue}
        companyId={filters.activeCompanyId}
        unitId={filters.activeUnitId}
        units={units}
        me={me}
        showGroupToggle={filters.showGroupToggle}
        wholeGroupMode={filters.effectiveWholeGroup}
        isFetching={dashboardQuery.isFetching}
        onMonthChange={filters.setMonthValue}
        onUnitChange={filters.onUnitChange}
        onToggleWholeGroup={filters.onToggleWholeGroup}
        onRefresh={() => void dashboardQuery.refetch()}
      />
      {dashboardQuery.isError ? (
        <Alert
          type="error"
          showIcon
          className="mb-4"
          title={t(reportingErrorKey(dashboardQuery.error))}
        />
      ) : null}
      <DashboardBody
        isPending={dashboardQuery.isPending}
        data={dashboardQuery.data}
        companyId={filters.activeCompanyId}
        perms={perms}
        onResetFilters={filters.resetFilters}
      />
    </div>
  );
}
