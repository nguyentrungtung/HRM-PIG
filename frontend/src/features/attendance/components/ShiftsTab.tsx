import { PlusOutlined } from '@ant-design/icons';
import { Button, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { useDeleteShift, useShifts, type Shift } from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';
import { ShiftModal } from './ShiftModal';

const hhmm = (time: string): string => time.slice(0, 5);

function ShiftRowActions({
  row,
  onEdit,
  onDelete,
}: {
  row: Shift;
  onEdit: (row: Shift) => void;
  onDelete: (row: Shift) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Space>
      <Button
        size="small"
        onClick={() => {
          onEdit(row);
        }}
      >
        {t('attendance.shifts.edit')}
      </Button>
      <Button
        size="small"
        danger
        onClick={() => {
          onDelete(row);
        }}
      >
        {t('attendance.shifts.delete')}
      </Button>
    </Space>
  );
}

function buildColumns(
  t: TFunction,
  canManage: boolean,
  onEdit: (row: Shift) => void,
  onDelete: (row: Shift) => void,
): ColumnsType<Shift> {
  const base: ColumnsType<Shift> = [
    {
      title: t('attendance.shifts.name'),
      dataIndex: 'name',
      render: (name: string, row) => (
        <Space>
          {name}
          {row.overnight && <Tag>{t('attendance.shifts.overnight')}</Tag>}
        </Space>
      ),
    },
    { title: t('attendance.shifts.start'), dataIndex: 'startTime', render: hhmm },
    { title: t('attendance.shifts.end'), dataIndex: 'endTime', render: hhmm },
    { title: t('attendance.shifts.breakMinutes'), dataIndex: 'breakMinutes', align: 'right' },
    { title: t('attendance.shifts.lateGrace'), dataIndex: 'lateGraceMinutes', align: 'right' },
    {
      title: t('attendance.shifts.earlyGrace'),
      dataIndex: 'earlyLeaveGraceMinutes',
      align: 'right',
    },
  ];
  return canManage
    ? [
        ...base,
        {
          title: t('attendance.shifts.actions'),
          key: 'actions',
          render: (_, row) => <ShiftRowActions row={row} onEdit={onEdit} onDelete={onDelete} />,
        },
      ]
    : base;
}

/** Shifts of the working company (US-19); HR adds, edits and deletes. */
export function ShiftsTab({
  companyId,
  canManage,
}: {
  companyId: string;
  canManage: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const list = useShifts(companyId);
  const remove = useDeleteShift();
  const [editing, setEditing] = useState<Shift | 'new' | null>(null);

  const askDelete = (row: Shift): void => {
    confirm({
      title: t('attendance.shifts.deleteConfirm', { name: row.name }),
      description: t('attendance.shifts.deleteDescription'),
      confirmText: t('attendance.shifts.delete'),
      onConfirm: () =>
        remove.mutateAsync(row.id).then(() => {
          notify.success('attendance.done.deleteShift');
        }),
    });
  };

  return (
    <div>
      {canManage && (
        <Button
          className="mb-4"
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => {
            setEditing('new');
          }}
        >
          {t('attendance.shifts.add')}
        </Button>
      )}
      <ErrorAlert error={list.error ?? remove.error} />
      <Table<Shift>
        rowKey="id"
        loading={list.isLoading}
        columns={buildColumns(t, canManage, setEditing, askDelete)}
        dataSource={list.data ?? []}
        locale={{ emptyText: t('attendance.shifts.empty') }}
        pagination={false}
      />
      {editing !== null && (
        <ShiftModal
          key={editing === 'new' ? 'new' : editing.id}
          companyId={companyId}
          shift={editing === 'new' ? null : editing}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
    </div>
  );
}
