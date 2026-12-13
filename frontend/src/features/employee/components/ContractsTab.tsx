import { EditOutlined, PlusOutlined, StopOutlined } from '@ant-design/icons';
import { Alert, Button, Skeleton, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { errorKey } from '../api/errors';
import { useContracts, type Contract, type ContractStatus } from '../api/useContracts';
import { ContractForm } from './ContractForm';
import { TerminateContractForm } from './TerminateContractForm';

const STATUS_COLORS: Record<ContractStatus, string> = {
  ACTIVE: 'green',
  EXPIRING: 'orange',
  EXPIRED: 'red',
  TERMINATED: 'default',
};

function day(value: string | null | undefined): string {
  return value ? dayjs(value).format('DD/MM/YYYY') : '—';
}

function actionsColumn(
  t: TFunction,
  onEdit: (c: Contract) => void,
  onTerminate: (c: Contract) => void,
): ColumnsType<Contract>[number] {
  return {
    title: '',
    key: 'actions',
    align: 'right',
    render: (_, c) =>
      c.status === 'TERMINATED' ? null : (
        <Space size={0}>
          <IconButton
            label={t('employee.contracts.edit')}
            icon={<EditOutlined />}
            onClick={() => {
              onEdit(c);
            }}
          />
          <IconButton
            label={t('employee.contracts.terminate')}
            icon={<StopOutlined />}
            onClick={() => {
              onTerminate(c);
            }}
          />
        </Space>
      ),
  };
}

function columns(
  t: TFunction,
  canEdit: boolean,
  onEdit: (c: Contract) => void,
  onTerminate: (c: Contract) => void,
): ColumnsType<Contract> {
  const base: ColumnsType<Contract> = [
    { title: t('employee.contracts.number'), dataIndex: 'number', key: 'number' },
    {
      title: t('employee.contracts.type'),
      dataIndex: 'type',
      key: 'type',
      render: (value: Contract['type']) => t(`employee.contracts.types.${value}`),
    },
    {
      title: t('employee.contracts.startDate'),
      dataIndex: 'startDate',
      key: 'startDate',
      render: day,
    },
    {
      title: t('employee.contracts.endDate'),
      key: 'endDate',
      render: (_, c) => (c.terminatedOn ? day(c.terminatedOn) : day(c.endDate)),
    },
    {
      title: t('employee.contracts.status'),
      dataIndex: 'status',
      key: 'status',
      render: (value: ContractStatus) => (
        <Tag color={STATUS_COLORS[value]}>{t(`employee.contracts.statuses.${value}`)}</Tag>
      ),
    },
  ];
  if (!canEdit) {
    return base;
  }
  return [...base, actionsColumn(t, onEdit, onTerminate)];
}

/** Labour contracts of an employee with their status (US-07). */
export function ContractsTab(props: {
  employeeId: string;
  canEdit: boolean;
  canViewDocs: boolean;
  /** The caller's own record ("Hồ sơ của tôi"): read-only. */
  mine?: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const contracts = useContracts(props.employeeId, props.mine);
  const [editing, setEditing] = useState<Contract | 'new' | null>(null);
  const [terminating, setTerminating] = useState<Contract | null>(null);
  if (contracts.error) {
    return <Alert type="error" showIcon title={t(errorKey(contracts.error))} />;
  }
  if (!contracts.data) {
    return <Skeleton active />;
  }
  return (
    <div>
      {props.canEdit && (
        <div className="mb-3 flex justify-end">
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing('new');
            }}
          >
            {t('employee.contracts.add')}
          </Button>
        </div>
      )}
      <Table<Contract>
        rowKey="id"
        size="middle"
        dataSource={contracts.data}
        columns={columns(t, props.canEdit, setEditing, setTerminating)}
        pagination={false}
        locale={{ emptyText: t('employee.contracts.empty') }}
      />
      {editing && (
        <ContractForm
          employeeId={props.employeeId}
          contract={editing === 'new' ? undefined : editing}
          canViewDocs={props.canViewDocs}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
      {terminating && (
        <TerminateContractForm
          contract={terminating}
          onClose={() => {
            setTerminating(null);
          }}
        />
      )}
    </div>
  );
}
