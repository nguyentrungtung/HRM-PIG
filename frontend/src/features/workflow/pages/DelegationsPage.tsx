import { Button, DatePicker, Form, Modal, Table, Tabs, Tag, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, toIsoDate } from '../../../shared/ui/dates';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { errorMessage } from '../api/errors';
import {
  useCreateDelegation,
  useDelegations,
  useRevokeDelegation,
  type Delegation,
} from '../api/useDelegations';
import { ErrorAlert } from '../components/ErrorAlert';

function CreateModal({
  companyId,
  onClose,
}: {
  companyId: string;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const create = useCreateDelegation(companyId);
  const [form] = Form.useForm<{ delegateEmployeeId: string; period: [Dayjs, Dayjs] }>();

  const submit = (vals: { delegateEmployeeId: string; period: [Dayjs, Dayjs] }): void => {
    const fromDate = toIsoDate(vals.period[0]);
    const toDate = toIsoDate(vals.period[1]);
    if (!fromDate || !toDate) return;
    void create.mutateAsync({ delegateEmployeeId: vals.delegateEmployeeId, fromDate, toDate }).then(
      () => {
        notify.success(t('workflow.delegations.done.create'));
        onClose();
      },
      () => undefined,
    );
  };

  return (
    <Modal
      open
      title={t('workflow.delegations.add')}
      okText={t('workflow.save')}
      cancelText={t('workflow.cancel')}
      confirmLoading={create.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={create.error} />
      <Form form={form} layout="vertical" onFinish={submit}>
        <Form.Item
          label={t('workflow.delegations.delegate')}
          name="delegateEmployeeId"
          rules={[{ required: true, message: t('workflow.required') }]}
        >
          <EmployeeSelect companyId={companyId} />
        </Form.Item>
        <Form.Item
          label={t('workflow.delegations.period')}
          name="period"
          rules={[{ required: true, message: t('workflow.required') }]}
        >
          <DatePicker.RangePicker className="w-full" format={DATE_FORMAT} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

interface ColOpts {
  t: TFunction;
  field: 'delegateName' | 'delegatorName';
  labelKey: string;
  onRevoke?: (row: Delegation) => void;
  busyId?: string | null;
}

function buildColumns({ t, field, labelKey, onRevoke, busyId }: ColOpts): ColumnsType<Delegation> {
  const cols: ColumnsType<Delegation> = [
    { title: t(labelKey), dataIndex: field },
    { title: t('workflow.delegations.period'), render: (_, r) => `${r.fromDate} → ${r.toDate}` },
    {
      title: t('workflow.types.status'),
      dataIndex: 'status',
      render: (status: Delegation['status']) => (
        <Tag color={status === 'ACTIVE' ? 'green' : undefined}>
          {t(`workflow.delegations.statuses.${status}`)}
        </Tag>
      ),
    },
  ];
  if (onRevoke) {
    cols.push({
      title: t('workflow.types.actions'),
      key: 'actions',
      render: (_, r) =>
        r.status === 'ACTIVE' ? (
          <Button
            size="small"
            danger
            loading={busyId === r.id}
            onClick={() => {
              onRevoke(r);
            }}
          >
            {t('workflow.delegations.revoke')}
          </Button>
        ) : null,
    });
  }
  return cols;
}

function useRevokeAction(companyId: string | undefined) {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  const revoke = useRevokeDelegation(companyId);
  const [busyId, setBusyId] = useState<string | null>(null);
  const onRevoke = (row: Delegation): void => {
    confirm({
      title: t('workflow.delegations.revokeConfirm', { name: row.delegateName }),
      description: `${row.fromDate} → ${row.toDate}`,
      confirmText: t('workflow.delegations.revoke'),
      onConfirm: async () => {
        setBusyId(row.id);
        try {
          await revoke.mutateAsync(row.id);
          notify.success(t('workflow.delegations.done.revoke'));
        } catch (err) {
          const { key, values } = errorMessage(err as Error);
          notify.error(t(key, values));
        } finally {
          setBusyId(null);
        }
      },
    });
  };
  return { busyId, onRevoke };
}

function DelegationTable({
  dataSource,
  loading,
  columns,
  emptyKey,
}: {
  dataSource: Delegation[];
  loading: boolean;
  columns: ColumnsType<Delegation>;
  emptyKey: string;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Table<Delegation>
      rowKey="id"
      loading={loading}
      dataSource={dataSource}
      columns={columns}
      locale={{ emptyText: t(emptyKey) }}
      pagination={false}
    />
  );
}

interface TabsOpts {
  t: TFunction;
  data: { given: Delegation[]; received: Delegation[] } | undefined;
  loading: boolean;
  onRevoke: (row: Delegation) => void;
  busyId: string | null;
}

function delegationTabs({ t, data, loading, onRevoke, busyId }: TabsOpts) {
  return [
    {
      key: 'given',
      label: t('workflow.delegations.givenTab'),
      children: (
        <DelegationTable
          dataSource={data?.given ?? []}
          loading={loading}
          columns={buildColumns({
            t,
            field: 'delegateName',
            labelKey: 'workflow.delegations.delegate',
            onRevoke,
            busyId,
          })}
          emptyKey="workflow.delegations.emptyGiven"
        />
      ),
    },
    {
      key: 'received',
      label: t('workflow.delegations.receivedTab'),
      children: (
        <DelegationTable
          dataSource={data?.received ?? []}
          loading={loading}
          columns={buildColumns({
            t,
            field: 'delegatorName',
            labelKey: 'workflow.delegations.delegator',
          })}
          emptyKey="workflow.delegations.emptyReceived"
        />
      ),
    },
  ];
}

/** Outgoing & incoming approval delegations with revoke + anti-chaining feedback (US-15). */
export function DelegationsPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const list = useDelegations(companyId);
  const { busyId, onRevoke } = useRevokeAction(companyId);
  const [creating, setCreating] = useState(false);
  const items = delegationTabs({ t, data: list.data, loading: list.isLoading, onRevoke, busyId });

  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <Typography.Title level={3} className="!mb-0">
          {t('workflow.delegations.title')}
        </Typography.Title>
        {can(me.data, companyId, 'REQUESTS:APPROVE') && (
          <Button
            type="primary"
            disabled={!companyId}
            onClick={() => {
              setCreating(true);
            }}
          >
            {t('workflow.delegations.add')}
          </Button>
        )}
      </div>
      <ErrorAlert error={list.error} />
      <Tabs items={items} />
      {creating && companyId && (
        <CreateModal
          companyId={companyId}
          onClose={() => {
            setCreating(false);
          }}
        />
      )}
    </section>
  );
}
