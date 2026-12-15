import {
  Button,
  Card,
  Checkbox,
  DatePicker,
  Form,
  Input,
  Select,
  Table,
  Tooltip,
  Typography,
} from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, formatDate, toIsoDate } from '../../../shared/ui/dates';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useAddHoliday,
  useDeleteHoliday,
  useHolidays,
  useUpdateWeeklyDaysOff,
  useWorkSchedule,
  type Holiday,
  type HolidayKind,
} from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';

const ISO_DAYS = [1, 2, 3, 4, 5, 6, 7];

function WeeklyDaysOff({
  companyId,
  canManage,
  days,
}: {
  companyId: string;
  canManage: boolean;
  days: number[];
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [picked, setPicked] = useState<number[]>(days);
  const save = useUpdateWeeklyDaysOff(companyId);

  const submit = (): void => {
    if (save.isPending || picked.length === 0) {
      return;
    }
    save.mutate(picked, {
      onSuccess: () => {
        notify.success('attendance.done.schedule');
      },
    });
  };

  return (
    <>
      <ErrorAlert error={save.error} />
      <Checkbox.Group
        disabled={!canManage}
        value={picked}
        options={ISO_DAYS.map((day) => ({
          value: day,
          label: t(`attendance.schedule.days.${String(day)}`),
        }))}
        onChange={(next) => {
          setPicked(next.map(Number));
        }}
      />
      {canManage && (
        <Tooltip title={picked.length === 0 ? t('attendance.schedule.minOneDayOff') : undefined}>
          <Button
            className="ml-4"
            type="primary"
            disabled={picked.length === 0}
            loading={save.isPending}
            onClick={submit}
          >
            {t('attendance.schedule.saveWeekly')}
          </Button>
        </Tooltip>
      )}
    </>
  );
}

interface HolidayValues {
  holidayDate: Dayjs;
  name: string;
  kind: HolidayKind;
}

const HOLIDAY_KINDS: readonly HolidayKind[] = ['HOLIDAY', 'COMPENSATORY'];

function HolidayKindField(): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.Item name="kind" label={t('attendance.schedule.holidayKind')}>
      <Select
        className="min-w-40"
        options={HOLIDAY_KINDS.map((kind) => ({
          value: kind,
          label: t(`attendance.schedule.holidayKinds.${kind}`),
        }))}
      />
    </Form.Item>
  );
}

function AddHoliday({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<HolidayValues>();
  const add = useAddHoliday(companyId);

  const submit = (values: HolidayValues): void => {
    if (add.isPending) {
      return;
    }
    add.mutate(
      {
        holidayDate: toIsoDate(values.holidayDate) ?? '',
        name: values.name.trim(),
        kind: values.kind,
      },
      {
        onSuccess: () => {
          notify.success('attendance.done.holiday');
          form.resetFields();
        },
      },
    );
  };

  return (
    <>
      <ErrorAlert error={add.error} />
      <Form
        form={form}
        layout="inline"
        onFinish={submit}
        className="mb-4 gap-y-2"
        initialValues={{ kind: 'HOLIDAY' }}
      >
        <Form.Item
          name="holidayDate"
          label={t('attendance.schedule.holidayDate')}
          rules={[{ required: true }]}
        >
          <DatePicker format={DATE_FORMAT} />
        </Form.Item>
        <Form.Item
          name="name"
          label={t('attendance.schedule.holidayName')}
          rules={[{ required: true, whitespace: true }, { max: 200 }]}
        >
          <Input maxLength={200} />
        </Form.Item>
        <HolidayKindField />
        <Button type="primary" htmlType="submit" loading={add.isPending}>
          {t('attendance.schedule.addHoliday')}
        </Button>
      </Form>
    </>
  );
}

function holidayColumns(
  t: TFunction,
  canManage: boolean,
  onDelete: (row: Holiday) => void,
): ColumnsType<Holiday> {
  const base: ColumnsType<Holiday> = [
    {
      title: t('attendance.schedule.holidayDate'),
      dataIndex: 'holidayDate',
      render: (v: string) => formatDate(v),
    },
    { title: t('attendance.schedule.holidayName'), dataIndex: 'name' },
    {
      title: t('attendance.schedule.holidayKind'),
      dataIndex: 'kind',
      render: (kind: HolidayKind | null | undefined) =>
        t(`attendance.schedule.holidayKinds.${kind ?? 'HOLIDAY'}`),
    },
  ];
  return canManage
    ? [
        ...base,
        {
          title: t('attendance.shifts.actions'),
          key: 'actions',
          render: (_: unknown, row: Holiday) => (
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
        },
      ]
    : base;
}

function HolidaysCard({
  companyId,
  canManage,
}: {
  companyId: string;
  canManage: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const [year, setYear] = useState(new Date().getFullYear());
  const holidays = useHolidays(companyId, year);
  const remove = useDeleteHoliday();

  const askDelete = (row: Holiday): void => {
    confirm({
      title: t('attendance.schedule.deleteConfirm', { name: row.name }),
      description: t('attendance.schedule.deleteDescription'),
      confirmText: t('attendance.schedule.delete'),
      onConfirm: () =>
        remove.mutateAsync(row.id).then(() => {
          notify.success('attendance.done.deleteHoliday');
        }),
    });
  };

  return (
    <Card title={t('attendance.schedule.holidaysTitle')}>
      <ErrorAlert error={holidays.error ?? remove.error} />
      <Select
        className="mb-4"
        aria-label={t('attendance.schedule.year')}
        value={year}
        options={[year - 1, year, year + 1].map((value) => ({ value, label: String(value) }))}
        onChange={setYear}
      />
      {canManage && <AddHoliday companyId={companyId} />}
      <Table<Holiday>
        rowKey="id"
        size="small"
        pagination={false}
        loading={holidays.isLoading}
        dataSource={holidays.data ?? []}
        locale={{ emptyText: t('attendance.schedule.emptyHolidays') }}
        columns={holidayColumns(t, canManage, askDelete)}
      />
    </Card>
  );
}

/** Weekly days off, the standard workdays of this month and the holidays of a year (US-19, BR-15). */
export function ScheduleTab({
  companyId,
  canManage,
}: {
  companyId: string;
  canManage: boolean;
}): ReactElement {
  const { t } = useTranslation();
  const now = new Date();
  const schedule = useWorkSchedule(companyId, now.getFullYear(), now.getMonth() + 1);

  return (
    <div>
      <ErrorAlert error={schedule.error} />
      <Card
        className="mb-4"
        title={t('attendance.schedule.weeklyTitle')}
        loading={schedule.isLoading}
      >
        {schedule.data && (
          <>
            <WeeklyDaysOff
              key={schedule.data.weeklyDaysOff.join(',')}
              companyId={companyId}
              canManage={canManage}
              days={schedule.data.weeklyDaysOff}
            />
            <Typography.Paragraph className="mt-4 mb-0">
              {t('attendance.schedule.standard', {
                month: schedule.data.month,
                year: schedule.data.year,
                days: schedule.data.standardWorkdays,
              })}
            </Typography.Paragraph>
          </>
        )}
      </Card>
      <HolidaysCard companyId={companyId} canManage={canManage} />
    </div>
  );
}
