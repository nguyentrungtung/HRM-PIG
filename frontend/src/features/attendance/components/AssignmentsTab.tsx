import { PlusOutlined } from '@ant-design/icons';
import { Button, DatePicker, Form, Modal, Select, Table } from 'antd';
import type { FormInstance } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, formatDate, toIsoDate } from '../../../shared/ui/dates';
import { EmployeeSelect } from '../../../shared/ui/EmployeeSelect';
import { rangeStartRequired } from '../../../shared/ui/formRules';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { useUnits } from '../../organization';
import {
  useAddAssignment,
  useDeleteAssignment,
  useShiftAssignments,
  useShifts,
  type ShiftAssignment,
} from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';

interface AssignForm {
  shiftId: string;
  targetType: 'UNIT' | 'EMPLOYEE';
  unitId?: string;
  employeeId?: string | null;
  period: [Dayjs | null, Dayjs | null];
}

/** Whom the shift is for: a unit, or one employee. */
function TargetFields({
  companyId,
  targetType,
}: {
  companyId: string;
  targetType: AssignForm['targetType'] | undefined;
}): ReactElement {
  const { t } = useTranslation();
  const units = useUnits(companyId);
  return (
    <>
      <Form.Item
        name="targetType"
        label={t('attendance.assignments.target')}
        tooltip={t('attendance.assignments.targetHint')}
        rules={[{ required: true }]}
      >
        <Select
          options={[
            { value: 'UNIT', label: t('attendance.assignments.targetType.UNIT') },
            { value: 'EMPLOYEE', label: t('attendance.assignments.targetType.EMPLOYEE') },
          ]}
        />
      </Form.Item>
      {targetType === 'EMPLOYEE' ? (
        <Form.Item
          name="employeeId"
          label={t('attendance.assignments.employee')}
          rules={[{ required: true }]}
        >
          <EmployeeSelect companyId={companyId} />
        </Form.Item>
      ) : (
        <Form.Item
          name="unitId"
          label={t('attendance.assignments.unit')}
          rules={[{ required: true }]}
        >
          <Select options={(units.data ?? []).map((u) => ({ value: u.id, label: u.name }))} />
        </Form.Item>
      )}
    </>
  );
}

function AssignFields({
  companyId,
  form,
}: {
  companyId: string;
  form: FormInstance<AssignForm>;
}): ReactElement {
  const { t } = useTranslation();
  const shifts = useShifts(companyId);
  const targetType = Form.useWatch('targetType', form);

  return (
    <Form form={form} layout="vertical" initialValues={{ targetType: 'UNIT' }}>
      <Form.Item
        name="shiftId"
        label={t('attendance.assignments.shift')}
        rules={[{ required: true }]}
      >
        <Select options={(shifts.data ?? []).map((s) => ({ value: s.id, label: s.name }))} />
      </Form.Item>
      <TargetFields companyId={companyId} targetType={targetType} />
      <Form.Item
        name="period"
        label={t('attendance.assignments.period')}
        tooltip={t('attendance.assignments.periodHint')}
        required
        rules={[rangeStartRequired(t)]}
      >
        <DatePicker.RangePicker
          className="w-full"
          format={DATE_FORMAT}
          allowEmpty={[false, true]}
          placeholder={[t('attendance.assignments.from'), t('attendance.assignments.to')]}
        />
      </Form.Item>
    </Form>
  );
}

function AssignModal({
  companyId,
  onClose,
}: {
  companyId: string;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<AssignForm>();
  const add = useAddAssignment(companyId);
  const submitting = useRef(false);

  const submit = async (): Promise<void> => {
    if (submitting.current || add.isPending) {
      return;
    }
    submitting.current = true;
    const values = await form.validateFields().catch(() => null);
    if (!values) {
      submitting.current = false;
      return;
    }
    add.mutate(
      {
        shiftId: values.shiftId,
        targetType: values.targetType,
        unitId: values.targetType === 'UNIT' ? values.unitId : null,
        employeeId: values.targetType === 'EMPLOYEE' ? values.employeeId : null,
        fromDate: toIsoDate(values.period[0]) ?? '',
        toDate: toIsoDate(values.period[1]) ?? null,
      },
      {
        onSuccess: () => {
          notify.success('attendance.done.assignment');
          onClose();
        },
        onSettled: () => {
          submitting.current = false;
        },
      },
    );
  };

  return (
    <Modal
      open
      title={t('attendance.assignments.add')}
      okText={t('attendance.assignments.save')}
      cancelText={t('common.cancel')}
      okButtonProps={{ loading: add.isPending }}
      onCancel={onClose}
      onOk={() => {
        void submit();
      }}
    >
      <ErrorAlert error={add.error} />
      <AssignFields companyId={companyId} form={form} />
    </Modal>
  );
}

function buildColumns(
  t: TFunction,
  unitNames: ReadonlyMap<string, string>,
  onDelete: ((row: ShiftAssignment) => void) | null,
): ColumnsType<ShiftAssignment> {
  const base: ColumnsType<ShiftAssignment> = [
    { title: t('attendance.assignments.shift'), dataIndex: 'shiftName' },
    {
      title: t('attendance.assignments.target'),
      key: 'target',
      render: (_, row) =>
        row.targetType === 'EMPLOYEE'
          ? (row.employeeName ?? row.employeeId)
          : ((row.unitId ? unitNames.get(row.unitId) : undefined) ??
            t('attendance.assignments.targetType.UNIT')),
    },
    {
      title: t('attendance.assignments.from'),
      dataIndex: 'fromDate',
      render: (v: string) => formatDate(v),
    },
    {
      title: t('attendance.assignments.to'),
      dataIndex: 'toDate',
      render: (v: string | null) => formatDate(v),
    },
  ];
  return onDelete
    ? [
        ...base,
        {
          title: t('attendance.shifts.actions'),
          key: 'actions',
          render: (_, row) => (
            <Button
              size="small"
              danger
              onClick={() => {
                onDelete(row);
              }}
            >
              {t('attendance.assignments.delete')}
            </Button>
          ),
        },
      ]
    : base;
}

function useDeletePrompt(): {
  error: Error | null;
  ask: (row: ShiftAssignment) => void;
} {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const remove = useDeleteAssignment();
  return {
    error: remove.error,
    ask: (row) => {
      confirm({
        title: t('attendance.assignments.deleteConfirm', { name: row.shiftName }),
        description: t('attendance.assignments.deleteDescription'),
        confirmText: t('attendance.assignments.delete'),
        onConfirm: () =>
          remove.mutateAsync(row.id).then(() => {
            notify.success('attendance.done.deleteAssignment');
          }),
      });
    },
  };
}

/** Shift assignments of units and employees (US-19, BR-14); a second assignment over the same dates is refused. */
export function AssignmentsTab({
  companyId,
  canManage,
}: {
  companyId: string;
  canManage: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const [adding, setAdding] = useState(false);
  const list = useShiftAssignments(companyId, page);
  const units = useUnits(companyId);
  const unitNames = new Map((units.data ?? []).map((u) => [u.id, u.name]));
  const del = useDeletePrompt();

  return (
    <div>
      {canManage && (
        <Button
          className="mb-4"
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => {
            setAdding(true);
          }}
        >
          {t('attendance.assignments.add')}
        </Button>
      )}
      <ErrorAlert error={list.error ?? del.error} />
      <Table<ShiftAssignment>
        rowKey="id"
        loading={list.isLoading}
        columns={buildColumns(t, unitNames, canManage ? del.ask : null)}
        dataSource={list.data?.content ?? []}
        locale={{ emptyText: t('attendance.assignments.empty') }}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: list.data?.totalElements ?? 0,
          onChange: (n) => {
            setPage(n - 1);
          },
        }}
      />
      {adding && (
        <AssignModal
          companyId={companyId}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
    </div>
  );
}
