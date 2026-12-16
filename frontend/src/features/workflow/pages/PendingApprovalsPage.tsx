import { Button, Space, Table, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { useWorkingCompany } from '../../workspace';
import { errorMessage } from '../api/errors';
import {
  useApproveRequest,
  usePendingApprovals,
  useRejectRequest,
  type RequestSummary,
} from '../api/useRequests';
import { ErrorAlert } from '../components/ErrorAlert';
import { QuotaTag } from '../components/QuotaTag';
import { RejectModal } from '../components/RejectModal';

const PAGE_SIZE = 20;

function formatPeriod(row: RequestSummary): string {
  if (row.fromDate && row.toDate) {
    return row.fromDate === row.toDate ? row.fromDate : `${row.fromDate} → ${row.toDate}`;
  }
  return '—';
}

function ApprovalActions({
  row,
  busy,
  t,
  onApprove,
  onReject,
  onView,
}: {
  row: RequestSummary;
  busy: boolean;
  t: TFunction;
  onApprove: (row: RequestSummary) => void;
  onReject: (row: RequestSummary) => void;
  onView: (id: string) => void;
}): ReactElement {
  return (
    <Space>
      <Button
        size="small"
        type="primary"
        loading={busy}
        onClick={() => {
          onApprove(row);
        }}
      >
        {t('workflow.requests.approve')}
      </Button>
      <Button
        size="small"
        danger
        disabled={busy}
        onClick={() => {
          onReject(row);
        }}
      >
        {t('workflow.requests.reject')}
      </Button>
      <Button
        size="small"
        onClick={() => {
          onView(row.id);
        }}
      >
        {t('workflow.requests.view')}
      </Button>
    </Space>
  );
}

interface ColumnOptions {
  t: TFunction;
  busyId: string | null;
  onApprove: (row: RequestSummary) => void;
  onReject: (row: RequestSummary) => void;
  onView: (id: string) => void;
}

function buildColumns({
  t,
  busyId,
  onApprove,
  onReject,
  onView,
}: ColumnOptions): ColumnsType<RequestSummary> {
  return [
    { title: t('workflow.requests.submitter'), dataIndex: 'submitterName' },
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
      title: t('workflow.requests.remainingLeave'),
      dataIndex: 'submitterRemainingLeave',
      render: (days: number | null | undefined) =>
        days === null || days === undefined
          ? '—'
          : t('workflow.requests.remainingLeaveDays', { days }),
    },
    {
      title: t('workflow.requests.submittedAt'),
      dataIndex: 'submittedAt',
      render: (value: string) => value.slice(0, 10),
    },
    {
      title: t('workflow.requests.actions'),
      key: 'actions',
      render: (_, row) => (
        <ApprovalActions
          row={row}
          busy={busyId === row.id}
          t={t}
          onApprove={onApprove}
          onReject={onReject}
          onView={onView}
        />
      ),
    },
  ];
}

function notifyMutation(
  promise: Promise<unknown>,
  doneKey: string,
  t: TFunction,
  notify: ReturnType<typeof useNotify>,
): Promise<void> {
  return promise.then(
    () => {
      notify.success(t(doneKey));
    },
    (err: unknown) => {
      const { key, values } = errorMessage(err as Error);
      notify.error(t(key, values));
    },
  );
}

function useApprovalMutations(t: TFunction, notify: ReturnType<typeof useNotify>) {
  const approve = useApproveRequest();
  const reject = useRejectRequest();
  const [busyId, setBusyId] = useState<string | null>(null);
  return {
    busyId,
    approve: (row: RequestSummary) => {
      if (busyId === row.id) return;
      setBusyId(row.id);
      void notifyMutation(
        approve.mutateAsync({ id: row.id, version: row.version }),
        'workflow.requests.done.approve',
        t,
        notify,
      ).finally(() => {
        setBusyId((cur) => (cur === row.id ? null : cur));
      });
    },
    rejectPending: reject.isPending,
    reject: (row: RequestSummary, reason: string, onDone: () => void) =>
      notifyMutation(
        reject.mutateAsync({ id: row.id, reason, version: row.version }).then(onDone),
        'workflow.requests.done.reject',
        t,
        notify,
      ),
  };
}

/** Inbox of requests waiting for the logged-in approver (US-14). */
export function PendingApprovalsPage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const notify = useNotify();
  const { companyId } = useWorkingCompany();
  const [page, setPage] = useState(0);
  const [rejectTarget, setRejectTarget] = useState<RequestSummary | null>(null);
  const list = usePendingApprovals(companyId, page, PAGE_SIZE);
  const actions = useApprovalMutations(t, notify);
  const columns = buildColumns({
    t,
    busyId: actions.busyId,
    onApprove: actions.approve,
    onReject: setRejectTarget,
    onView: (id) => {
      void navigate(paths.request(id));
    },
  });

  return (
    <div>
      <Typography.Title level={3} className="mb-4">
        {t('workflow.requests.approvalsTitle')}
      </Typography.Title>
      <ErrorAlert error={list.error} />
      <Table<RequestSummary>
        rowKey="id"
        loading={list.isLoading}
        columns={columns}
        dataSource={list.data?.content ?? []}
        locale={{ emptyText: t('workflow.requests.emptyApprovals') }}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: list.data?.totalElements ?? 0,
          onChange: (p) => {
            setPage(p - 1);
          },
        }}
      />
      <RejectModal
        open={Boolean(rejectTarget)}
        loading={actions.rejectPending}
        onCancel={() => {
          setRejectTarget(null);
        }}
        onConfirm={(reason) =>
          rejectTarget
            ? actions.reject(rejectTarget, reason, () => {
                setRejectTarget(null);
              })
            : Promise.resolve()
        }
      />
    </div>
  );
}
