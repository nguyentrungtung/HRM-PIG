import { PlusOutlined } from '@ant-design/icons';
import { Button, Select, Space, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { errorMessage } from '../api/errors';
import {
  REQUEST_STATUSES,
  useCancelRequest,
  useMyRequests,
  type RequestStatus,
  type RequestSummary,
} from '../api/useRequests';
import { ErrorAlert } from '../components/ErrorAlert';
import { QuotaTag } from '../components/QuotaTag';
import { RequestStatusTag } from '../components/RequestStatusTag';

const PAGE_SIZE = 20;

function formatPeriod(row: RequestSummary): string {
  if (row.fromDate && row.toDate) {
    return row.fromDate === row.toDate ? row.fromDate : `${row.fromDate} → ${row.toDate}`;
  }
  return '—';
}

function RowActions({
  row,
  t,
  onView,
  onCancel,
}: {
  row: RequestSummary;
  t: TFunction;
  onView: (id: string) => void;
  onCancel: (row: RequestSummary) => void;
}): ReactElement {
  const open = row.status === 'PENDING' || row.status === 'IN_REVIEW';
  return (
    <Space>
      <Button
        size="small"
        onClick={() => {
          onView(row.id);
        }}
      >
        {t('workflow.requests.view')}
      </Button>
      {open && (
        <Button
          size="small"
          danger
          onClick={() => {
            onCancel(row);
          }}
        >
          {t('workflow.requests.cancelRequest')}
        </Button>
      )}
    </Space>
  );
}

function buildColumns(
  t: TFunction,
  onView: (id: string) => void,
  onCancel: (row: RequestSummary) => void,
): ColumnsType<RequestSummary> {
  return [
    {
      title: t('workflow.requests.type'),
      dataIndex: 'typeName',
      render: (name: string, row) => (
        <>
          <Link to={paths.request(row.id)}>{name}</Link>{' '}
          <QuotaTag seq={row.quotaSeq} limit={row.quotaLimit} />
        </>
      ),
    },
    { title: t('workflow.requests.periodOrDate'), render: (_, row) => formatPeriod(row) },
    {
      title: t('workflow.requests.days'),
      dataIndex: 'days',
      render: (days: number | null | undefined) => days ?? '—',
    },
    {
      title: t('workflow.requests.status'),
      dataIndex: 'status',
      render: (value: RequestStatus) => <RequestStatusTag status={value} />,
    },
    {
      title: t('workflow.requests.currentStep'),
      render: (_, row) =>
        row.currentStep === null || row.currentStep === undefined
          ? '—'
          : t('workflow.requests.stepProgress', {
              current: row.currentStep,
              total: row.totalSteps,
            }),
    },
    {
      title: t('workflow.requests.actions'),
      key: 'actions',
      render: (_, row) => <RowActions row={row} t={t} onView={onView} onCancel={onCancel} />,
    },
  ];
}

function PageHeader({
  status,
  canCreate,
  t,
  onStatusChange,
  onCreate,
}: {
  status: RequestStatus | undefined;
  canCreate: boolean;
  t: TFunction;
  onStatusChange: (next: RequestStatus | undefined) => void;
  onCreate: () => void;
}): ReactElement {
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
      <Typography.Title level={3} className="mb-0">
        {t('workflow.requests.mineTitle')}
      </Typography.Title>
      <Space>
        <Select<RequestStatus | 'ALL'>
          aria-label={t('workflow.requests.status')}
          className="min-w-44"
          value={status ?? 'ALL'}
          onChange={(next) => {
            onStatusChange(next === 'ALL' ? undefined : next);
          }}
          options={[
            { value: 'ALL', label: t('workflow.requests.allStatuses') },
            ...REQUEST_STATUSES.map((s) => ({
              value: s,
              label: t(`workflow.requests.statuses.${s}`),
            })),
          ]}
        />
        {canCreate && (
          <Button type="primary" icon={<PlusOutlined />} onClick={onCreate}>
            {t('workflow.requests.create')}
          </Button>
        )}
      </Space>
    </div>
  );
}

function useCancelAction(
  t: TFunction,
  confirm: ReturnType<typeof useConfirm>,
  notify: ReturnType<typeof useNotify>,
): (row: RequestSummary) => void {
  const cancel = useCancelRequest();
  return (row) => {
    confirm({
      title: t('workflow.requests.cancelConfirm'),
      description: t('workflow.requests.cancelDescription'),
      confirmText: t('workflow.requests.cancelRequest'),
      onConfirm: () =>
        cancel.mutateAsync({ id: row.id, version: row.version }).then(
          () => {
            notify.success(t('workflow.requests.done.cancel'));
          },
          (err: unknown) => {
            const { key, values } = errorMessage(err as Error);
            notify.error(t(key, values));
          },
        ),
    });
  };
}

/** "My requests" page (US-13): filter by status, cancel open requests, open details. */
export function MyRequestsPage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const notify = useNotify();
  const confirm = useConfirm();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const canCreate = can(me.data, companyId, 'REQUESTS:CREATE');
  const [status, setStatus] = useState<RequestStatus | undefined>(undefined);
  const [page, setPage] = useState(0);
  const list = useMyRequests(companyId, status, page, PAGE_SIZE);
  const handleCancel = useCancelAction(t, confirm, notify);
  const columns = buildColumns(
    t,
    (id) => {
      void navigate(paths.request(id));
    },
    handleCancel,
  );

  return (
    <div>
      <PageHeader
        status={status}
        canCreate={canCreate}
        t={t}
        onStatusChange={(next) => {
          setStatus(next);
          setPage(0);
        }}
        onCreate={() => {
          void navigate(paths.newRequest);
        }}
      />
      <ErrorAlert error={list.error} />
      <Table<RequestSummary>
        rowKey="id"
        loading={list.isLoading}
        columns={columns}
        dataSource={list.data?.content ?? []}
        locale={{ emptyText: t('workflow.requests.emptyMine') }}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: list.data?.totalElements ?? 0,
          onChange: (p) => {
            setPage(p - 1);
          },
        }}
      />
    </div>
  );
}
