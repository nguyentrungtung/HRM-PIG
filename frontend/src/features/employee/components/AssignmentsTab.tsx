import { CloseCircleOutlined, EditOutlined } from '@ant-design/icons';
import { Alert, Button, Popconfirm, Skeleton, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../shared/ui/IconButton';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import {
  useAssignments,
  useCancelAssignment,
  type AssignmentStatus,
  type WorkAssignment,
} from '../api/useAssignments';
import type { Employee } from '../api/useEmployees';
import { AssignmentForm } from './AssignmentForm';
import { EndPostForm } from './EndPostForm';

const STATUS_COLORS: Record<AssignmentStatus, string> = {
  PENDING: 'blue',
  CURRENT: 'green',
  ENDED: 'default',
};

function day(value: string | null | undefined): string {
  return value ? dayjs(value).format('DD/MM/YYYY') : '—';
}

interface Actions {
  /** The first main post follows the hire date: it cannot be cancelled. */
  firstPrimaryId?: string;
  onEnd: (row: WorkAssignment) => void;
  onCancel: (row: WorkAssignment) => void;
}

function actionsColumn(t: TFunction, actions: Actions): ColumnsType<WorkAssignment>[number] {
  return {
    title: '',
    key: 'actions',
    align: 'right',
    render: (_, row) => (
      <Space size={0}>
        {row.kind === 'CONCURRENT' && (
          <IconButton
            label={t('employee.assignments.end')}
            icon={<EditOutlined />}
            onClick={() => {
              actions.onEnd(row);
            }}
          />
        )}
        {row.status === 'PENDING' && row.id !== actions.firstPrimaryId && (
          <Popconfirm
            title={t('employee.assignments.cancelConfirm')}
            okText={t('employee.assignments.cancel')}
            cancelText={t('employee.form.cancel')}
            onConfirm={() => {
              actions.onCancel(row);
            }}
          >
            <Button
              type="text"
              icon={<CloseCircleOutlined />}
              aria-label={t('employee.assignments.cancel')}
              title={t('employee.assignments.cancel')}
            />
          </Popconfirm>
        )}
      </Space>
    ),
  };
}

function columns(t: TFunction, actions: Actions | null): ColumnsType<WorkAssignment> {
  const base: ColumnsType<WorkAssignment> = [
    {
      title: t('employee.assignments.kind'),
      dataIndex: 'kind',
      key: 'kind',
      render: (value: WorkAssignment['kind']) => t(`employee.assignments.kinds.${value}`),
    },
    {
      title: t('employee.fields.unit'),
      key: 'unit',
      render: (_, row) => row.unitName ?? '—',
    },
    { title: t('employee.fields.jobTitle'), dataIndex: 'jobTitle', key: 'jobTitle' },
    {
      title: t('employee.assignments.startDate'),
      dataIndex: 'startDate',
      key: 'start',
      render: day,
    },
    { title: t('employee.assignments.endDate'), dataIndex: 'endDate', key: 'end', render: day },
    {
      title: t('employee.contracts.status'),
      dataIndex: 'status',
      key: 'status',
      render: (value: AssignmentStatus) => (
        <Tag color={STATUS_COLORS[value]}>{t(`employee.assignments.statuses.${value}`)}</Tag>
      ),
    },
  ];
  return actions ? [...base, actionsColumn(t, actions)] : base;
}

/** Row actions for people who may change the history: end a concurrent post, cancel a pending row. */
function useActions(canEdit: boolean, onEnd: (row: WorkAssignment) => void): Actions | null {
  const notify = useNotify();
  const cancel = useCancelAssignment();
  if (!canEdit) {
    return null;
  }
  return {
    onEnd,
    onCancel: (row) => {
      cancel.mutate(row.id, {
        onSuccess: () => {
          notify.success('employee.assignments.cancelled');
        },
        onError: (error) => {
          notify.error(errorKey(error));
        },
      });
    },
  };
}

function Toolbar({ onAdd }: { onAdd: (mode: 'transfer' | 'concurrent') => void }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-3 flex justify-end gap-2">
      <Button
        onClick={() => {
          onAdd('concurrent');
        }}
      >
        {t('employee.assignments.addConcurrent')}
      </Button>
      <Button
        type="primary"
        onClick={() => {
          onAdd('transfer');
        }}
      >
        {t('employee.assignments.transfer')}
      </Button>
    </div>
  );
}

/** "Quá trình công tác": transfers and concurrent posts of an employee (FR-05); read-only for `mine`. */
export function AssignmentsTab(props: {
  employee: Employee;
  canEdit: boolean;
  mine?: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const history = useAssignments(props.employee.id, props.mine);
  const [adding, setAdding] = useState<'transfer' | 'concurrent' | null>(null);
  const [ending, setEnding] = useState<WorkAssignment | null>(null);
  const actions = useActions(props.canEdit, setEnding);
  if (history.error) {
    return <Alert type="error" showIcon title={t(errorKey(history.error))} />;
  }
  if (!history.data) {
    return <Skeleton active />;
  }
  return (
    <div>
      {props.canEdit && <Toolbar onAdd={setAdding} />}
      <Table<WorkAssignment>
        rowKey="id"
        size="middle"
        dataSource={history.data}
        columns={columns(
          t,
          actions && {
            ...actions,
            firstPrimaryId: history.data.find((r) => r.kind === 'PRIMARY')?.id,
          },
        )}
        pagination={false}
        locale={{ emptyText: t('employee.assignments.empty') }}
      />
      {adding && (
        <AssignmentForm
          employee={props.employee}
          mode={adding}
          onClose={() => {
            setAdding(null);
          }}
        />
      )}
      {ending && (
        <EndPostForm
          post={ending}
          onClose={() => {
            setEnding(null);
          }}
        />
      )}
    </div>
  );
}
