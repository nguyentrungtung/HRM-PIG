import { Button, Card, DatePicker, Form, Input, InputNumber, Select, Table } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, formatDate, toIsoDate } from '../../../../shared/ui/dates';
import { EmployeeSelect } from '../../../../shared/ui/EmployeeSelect';
import { useConfirm } from '../../../../shared/ui/useConfirm';
import { useNotify } from '../../../../shared/ui/useNotify';
import {
  useAddReducedHours,
  useDeleteReducedHours,
  useReducedHours,
  type ReducedHours,
  type ReducedHoursRequest,
} from '../../api/useTimesheet';
import { ErrorAlert } from '../ErrorAlert';

interface ReducedValues {
  employeeId: string;
  kind: ReducedHoursRequest['kind'];
  range: [Dayjs, Dayjs];
  minutes: number;
  note?: string;
}

const KINDS: readonly ReducedHoursRequest['kind'][] = ['NURSING', 'MENSTRUATION'];

function toRequest(values: ReducedValues): ReducedHoursRequest {
  const note = values.note?.trim() ?? '';
  return {
    employeeId: values.employeeId,
    kind: values.kind,
    fromDate: toIsoDate(values.range[0]) ?? '',
    toDate: toIsoDate(values.range[1]) ?? '',
    minutes: values.minutes,
    note: note === '' ? null : note,
  };
}

function WhoAndKind({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="employeeId"
        label={t('attendance.reduced.employee')}
        rules={[{ required: true }]}
      >
        <EmployeeSelect companyId={companyId} />
      </Form.Item>
      <Form.Item name="kind" label={t('attendance.reduced.kind')} rules={[{ required: true }]}>
        <Select
          options={KINDS.map((kind) => ({
            value: kind,
            label: t(`attendance.reduced.kinds.${kind}`),
          }))}
        />
      </Form.Item>
    </>
  );
}

function AddReduced({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<ReducedValues>();
  const add = useAddReducedHours();

  const submit = (values: ReducedValues): void => {
    if (add.isPending) {
      return;
    }
    add.mutate(
      { companyId, body: toRequest(values) },
      {
        onSuccess: () => {
          notify.success('attendance.reduced.saved');
          form.resetFields();
        },
      },
    );
  };

  return (
    <>
      <ErrorAlert error={add.error} />
      <Form<ReducedValues>
        form={form}
        layout="vertical"
        onFinish={submit}
        initialValues={{ kind: 'NURSING', minutes: 60 }}
        className="grid gap-x-4 md:grid-cols-3"
      >
        <WhoAndKind companyId={companyId} />
        <Form.Item name="range" label={t('attendance.reduced.range')} rules={[{ required: true }]}>
          <DatePicker.RangePicker format={DATE_FORMAT} className="w-full" />
        </Form.Item>
        <Form.Item
          name="minutes"
          label={t('attendance.reduced.minutes')}
          rules={[{ required: true }]}
        >
          <InputNumber min={1} max={120} className="w-full" />
        </Form.Item>
        <Form.Item name="note" label={t('attendance.reduced.note')} rules={[{ max: 500 }]}>
          <Input maxLength={500} />
        </Form.Item>
        <Form.Item label=" ">
          <Button type="primary" htmlType="submit" loading={add.isPending}>
            {t('attendance.reduced.add')}
          </Button>
        </Form.Item>
      </Form>
    </>
  );
}

function reducedColumns(
  t: TFunction,
  onDelete: ((row: ReducedHours) => void) | null,
): ColumnsType<ReducedHours> {
  const columns: ColumnsType<ReducedHours> = [
    { title: t('attendance.timesheet.code'), dataIndex: 'employeeCode', width: 100 },
    { title: t('attendance.timesheet.name'), dataIndex: 'fullName' },
    {
      title: t('attendance.reduced.kind'),
      dataIndex: 'kind',
      render: (kind: ReducedHours['kind']) => t(`attendance.reduced.kinds.${kind}`),
    },
    {
      title: t('attendance.reduced.range'),
      key: 'range',
      render: (_: unknown, row: ReducedHours) =>
        `${formatDate(row.fromDate)} – ${formatDate(row.toDate)}`,
    },
    { title: t('attendance.reduced.minutes'), dataIndex: 'minutes', width: 100 },
    { title: t('attendance.reduced.note'), dataIndex: 'note' },
  ];
  if (onDelete) {
    columns.push({
      key: 'actions',
      width: 80,
      render: (_: unknown, row: ReducedHours) => (
        <Button
          size="small"
          danger
          onClick={() => {
            onDelete(row);
          }}
        >
          {t('attendance.schedule.delete')}
        </Button>
      ),
    });
  }
  return columns;
}

/** Reduced working time of women employees (Q16: nursing a child under 12 months, menstruation). */
export function ReducedHoursTab({
  companyId,
  canUpdate,
}: {
  companyId: string;
  canUpdate: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const entries = useReducedHours(companyId);
  const remove = useDeleteReducedHours();
  const askDelete = (row: ReducedHours): void => {
    confirm({
      title: t('attendance.reduced.deleteConfirm', { name: row.fullName }),
      description: t('attendance.reduced.deleteDescription'),
      confirmText: t('attendance.schedule.delete'),
      onConfirm: () =>
        remove.mutateAsync(row.id).then(() => {
          notify.success('attendance.reduced.deleted');
        }),
    });
  };

  return (
    <Card title={t('attendance.reduced.title')}>
      {canUpdate && <AddReduced companyId={companyId} />}
      <ErrorAlert error={entries.error ?? remove.error} />
      <Table<ReducedHours>
        rowKey="id"
        size="small"
        loading={entries.isLoading}
        dataSource={entries.data ?? []}
        locale={{ emptyText: t('attendance.reduced.empty') }}
        columns={reducedColumns(t, canUpdate ? askDelete : null)}
      />
    </Card>
  );
}
