import { DownloadOutlined } from '@ant-design/icons';
import { Alert, Button, Table, Tag, Typography, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import { type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useMe, type CurrentAccount } from '../../identity';
import { useCompanies, useWorkingCompany } from '../../workspace';
import { reportingErrorKey } from '../api/errors';
import { useAuditLogState } from '../api/useAuditLogFilters';
import {
  useAuditLogs,
  useExportAuditLogs,
  type AuditAction,
  type AuditLogItem,
} from '../api/useReporting';
import { AuditLogFilterBar } from '../components/AuditLogFilterBar';
import { ForbiddenReportingView } from '../components/ForbiddenReportingView';

const ACTION_COLORS: Record<AuditAction, string> = {
  VIEW_SENSITIVE: 'orange',
  CREATE: 'green',
  UPDATE: 'blue',
  DELETE: 'red',
  VIEW: 'default',
  EXPORT: 'purple',
};

function buildColumns(t: TFunction): TableColumnsType<AuditLogItem> {
  return [
    {
      title: t('reporting.auditLogs.columns.occurredAt'),
      dataIndex: 'occurredAtDisplay',
      width: 170,
    },
    { title: t('reporting.auditLogs.columns.actor'), dataIndex: 'actorDisplay', width: 210 },
    {
      title: t('reporting.auditLogs.columns.ip'),
      dataIndex: 'ipAddress',
      width: 140,
      render: (ip: string | null | undefined) => ip ?? '—',
    },
    { title: t('reporting.auditLogs.columns.company'), dataIndex: 'companyName', width: 180 },
    {
      title: t('reporting.auditLogs.columns.action'),
      dataIndex: 'action',
      width: 170,
      render: (action: AuditAction) => (
        <Tag color={ACTION_COLORS[action]}>{t(`reporting.auditLogs.actions.${action}`)}</Tag>
      ),
    },
    {
      title: t('reporting.auditLogs.columns.entityType'),
      dataIndex: 'entityType',
      width: 160,
      render: (entityType: string) =>
        t(`reporting.auditLogs.entityTypes.${entityType}`, { defaultValue: entityType }),
    },
    {
      title: t('reporting.auditLogs.columns.target'),
      key: 'target',
      width: 220,
      render: (_: unknown, row: AuditLogItem) => row.entityLabel ?? row.entityId,
    },
    {
      title: t('reporting.auditLogs.columns.fields'),
      dataIndex: 'fieldLabels',
      render: (labels: string[]) => (labels.length > 0 ? labels.join(', ') : '—'),
    },
  ];
}

function canReadAuditLogs(me: CurrentAccount | null | undefined): boolean {
  if (!me) return false;
  return me.systemAdmin || me.companies.some((c) => c.permissions.includes('AUDIT_LOGS:VIEW'));
}

function isWholeGroupUser(me: CurrentAccount | null | undefined): boolean {
  return me?.systemAdmin === true || me?.scope.wholeGroup === true;
}

function AuditLogsTable({
  logsQuery,
  page,
  size,
  onPageChange,
}: {
  logsQuery: ReturnType<typeof useAuditLogs>;
  page: number;
  size: number;
  onPageChange: (nextPage: number, nextSize: number) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      {logsQuery.isError ? (
        <Alert
          type="error"
          showIcon
          className="mb-4"
          title={t(reportingErrorKey(logsQuery.error))}
        />
      ) : null}
      <Table<AuditLogItem>
        rowKey="id"
        loading={logsQuery.isFetching}
        columns={buildColumns(t)}
        dataSource={logsQuery.data?.content ?? []}
        scroll={{ x: 'max-content' }}
        locale={{ emptyText: t('reporting.auditLogs.empty') }}
        pagination={{
          current: page + 1,
          pageSize: size,
          total: logsQuery.data?.totalElements ?? 0,
          showSizeChanger: true,
          pageSizeOptions: [20, 50, 100],
          onChange: onPageChange,
        }}
      />
    </>
  );
}

function AuditLogsHeader({
  exporting,
  canExport,
  onExport,
}: {
  exporting: boolean;
  canExport: boolean;
  onExport: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <Typography.Title level={3} className="!mb-0">
        {t('reporting.auditLogs.title')}
      </Typography.Title>
      <Button
        type="primary"
        icon={<DownloadOutlined />}
        loading={exporting}
        disabled={!canExport}
        onClick={onExport}
      >
        {t('reporting.auditLogs.export')}
      </Button>
    </div>
  );
}

/** Audit log search & export screen (US-51, UC-31, BR-42, NFR-05). */
export function AuditLogsPage(): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const me = useMe();
  const companiesQuery = useCompanies();
  const working = useWorkingCompany();
  const hasPermission = canReadAuditLogs(me.data);
  const isWholeGroup = isWholeGroupUser(me.data);
  const state = useAuditLogState(isWholeGroup, working.companyId);
  const logsQuery = useAuditLogs(state.filters, hasPermission);
  const exportMutation = useExportAuditLogs();

  if (me.data !== undefined && !hasPermission) {
    return <ForbiddenReportingView titleKey="reporting.auditLogs.title" />;
  }

  const companyOptions = [
    ...(isWholeGroup ? [{ value: '', label: t('reporting.auditLogs.filters.allCompanies') }] : []),
    ...(companiesQuery.data ?? []).map((c) => ({ value: c.id, label: c.name })),
  ];

  return (
    <div className="p-4 sm:p-6">
      <AuditLogsHeader
        exporting={exportMutation.isPending}
        canExport={hasPermission}
        onExport={() => {
          exportMutation.mutate(state.filters, {
            onSuccess: () => {
              notify.success('reporting.auditLogs.done.export');
            },
            onError: (err) => {
              notify.error(t(reportingErrorKey(err)));
            },
          });
        }}
      />
      <AuditLogFilterBar
        isWholeGroup={isWholeGroup}
        employeeSelectCompanyId={state.effectiveCompanyId ?? working.companyId}
        companyOptions={companyOptions}
        {...state}
      />
      <AuditLogsTable
        logsQuery={logsQuery}
        page={state.page}
        size={state.size}
        onPageChange={(nextPage, nextSize) => {
          state.setPage(nextPage - 1);
          state.setSize(nextSize);
        }}
      />
    </div>
  );
}
