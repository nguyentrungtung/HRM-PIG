import { Alert, Table, Tag, type TableColumnsType } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useMe, type CurrentAccount } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { reportingErrorKey } from '../api/errors';
import {
  useCompanyUnitHeadcount,
  useExportHeadcountReport,
  useHeadcountReport,
  type CompanyHeadcountItem,
  type HeadcountReportResponse,
  type UnitHeadcountItem,
} from '../api/useReporting';
import { ForbiddenReportingView } from '../components/ForbiddenReportingView';
import { HeadcountToolbar } from '../components/HeadcountToolbar';

function metricColumns<
  T extends {
    opening: number;
    joined: number;
    left: number;
    closing: number;
    turnoverRatePct: number;
    expiringContracts: number;
    contracts: { probation: number; fixedTerm: number; indefinite: number; noContract: number };
  },
>(t: TFunction): TableColumnsType<T> {
  return [
    { title: t('reporting.headcount.columns.opening'), dataIndex: 'opening', align: 'right' },
    { title: t('reporting.headcount.columns.joined'), dataIndex: 'joined', align: 'right' },
    { title: t('reporting.headcount.columns.left'), dataIndex: 'left', align: 'right' },
    { title: t('reporting.headcount.columns.closing'), dataIndex: 'closing', align: 'right' },
    {
      title: t('reporting.headcount.columns.turnoverRate'),
      dataIndex: 'turnoverRatePct',
      align: 'right',
      render: (val: number) => `${val.toFixed(2)}%`,
    },
    {
      title: t('reporting.headcount.columns.expiring'),
      dataIndex: 'expiringContracts',
      align: 'right',
    },
    {
      title: t('reporting.headcount.columns.probation'),
      key: 'probation',
      align: 'right',
      render: (_: unknown, row: T) => row.contracts.probation,
    },
    {
      title: t('reporting.headcount.columns.fixedTerm'),
      key: 'fixedTerm',
      align: 'right',
      render: (_: unknown, row: T) => row.contracts.fixedTerm,
    },
    {
      title: t('reporting.headcount.columns.indefinite'),
      key: 'indefinite',
      align: 'right',
      render: (_: unknown, row: T) => row.contracts.indefinite,
    },
    {
      title: t('reporting.headcount.columns.noContract'),
      key: 'noContract',
      align: 'right',
      render: (_: unknown, row: T) => row.contracts.noContract,
    },
  ];
}

function companyColumns(t: TFunction): TableColumnsType<CompanyHeadcountItem> {
  return [
    {
      title: t('reporting.headcount.columns.company'),
      key: 'companyName',
      width: 220,
      render: (_: unknown, row: CompanyHeadcountItem) => (
        <span className={row.companyId === null ? 'font-semibold' : undefined}>
          {row.companyName}
          {row.companyStatus && row.companyStatus !== 'ACTIVE' ? (
            <Tag className="ml-2" color="default">
              {t('reporting.headcount.statusInactive')}
            </Tag>
          ) : null}
        </span>
      ),
    },
    ...metricColumns<CompanyHeadcountItem>(t),
  ];
}

function unitColumns(t: TFunction): TableColumnsType<UnitHeadcountItem> {
  return [
    {
      title: t('reporting.headcount.columns.unit'),
      key: 'unitName',
      width: 220,
      render: (_: unknown, row: UnitHeadcountItem) => `${row.unitName} (${row.unitCode})`,
    },
    ...metricColumns<UnitHeadcountItem>(t),
  ];
}

function UnitBreakdownTable({
  companyId,
  month,
}: {
  companyId: string;
  month: string;
}): ReactElement {
  const { t } = useTranslation();
  const unitsQuery = useCompanyUnitHeadcount(companyId, month);
  if (unitsQuery.isError) {
    return <Alert type="error" showIcon title={t(reportingErrorKey(unitsQuery.error))} />;
  }
  return (
    <Table<UnitHeadcountItem>
      rowKey="unitId"
      size="small"
      pagination={false}
      loading={unitsQuery.isFetching}
      columns={unitColumns(t)}
      dataSource={unitsQuery.data ?? []}
      scroll={{ x: 'max-content' }}
    />
  );
}

function canViewReports(me: CurrentAccount | null | undefined): boolean {
  if (!me) return false;
  return me.systemAdmin || me.companies.some((c) => c.permissions.includes('REPORTS:VIEW'));
}

function isWholeGroupUser(me: CurrentAccount | null | undefined): boolean {
  return me?.systemAdmin === true || me?.scope.wholeGroup === true;
}

function buildRows(data: HeadcountReportResponse | undefined): CompanyHeadcountItem[] {
  if (!data) return [];
  return data.groupTotal ? [...data.companies, data.groupTotal] : data.companies;
}

function HeadcountCompanyTable({
  month,
  reportQuery,
}: {
  month: string;
  reportQuery: ReturnType<typeof useHeadcountReport>;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      {reportQuery.isError && (
        <Alert
          type="error"
          showIcon
          className="mb-4"
          title={t(reportingErrorKey(reportQuery.error))}
        />
      )}
      <Table<CompanyHeadcountItem>
        rowKey={(row) => row.companyId ?? 'GROUP_TOTAL'}
        loading={reportQuery.isFetching}
        columns={companyColumns(t)}
        dataSource={buildRows(reportQuery.data)}
        pagination={false}
        scroll={{ x: 'max-content' }}
        locale={{ emptyText: t('reporting.headcount.empty') }}
        expandable={{
          rowExpandable: (row) => row.companyId !== null,
          expandedRowRender: (row) =>
            row.companyId ? <UnitBreakdownTable companyId={row.companyId} month={month} /> : null,
        }}
      />
    </>
  );
}

/** Consolidated monthly headcount & contract breakdown report (US-23, UC-15, NFR-05). */
export function HeadcountReportPage(): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const me = useMe();
  const working = useWorkingCompany();
  const hasPermission = canViewReports(me.data);
  const [monthValue, setMonthValue] = useState<Dayjs>(() => dayjs());
  const month = monthValue.format('YYYY-MM');
  const scopedCompanyId = isWholeGroupUser(me.data) ? undefined : working.companyId;
  const reportQuery = useHeadcountReport(month, scopedCompanyId, hasPermission);
  const exportMutation = useExportHeadcountReport();

  if (me.data !== undefined && !hasPermission) {
    return <ForbiddenReportingView titleKey="reporting.headcount.title" />;
  }

  return (
    <div className="p-4 sm:p-6">
      <HeadcountToolbar
        scope={reportQuery.data?.scope}
        monthValue={monthValue}
        exporting={exportMutation.isPending}
        canExport={hasPermission}
        onMonthChange={setMonthValue}
        onExport={() => {
          exportMutation.mutate(
            { month, companyId: scopedCompanyId },
            {
              onSuccess: () => {
                notify.success('reporting.headcount.done.export');
              },
              onError: (err) => {
                notify.error(t(reportingErrorKey(err)));
              },
            },
          );
        }}
      />
      <HeadcountCompanyTable month={month} reportQuery={reportQuery} />
    </div>
  );
}
