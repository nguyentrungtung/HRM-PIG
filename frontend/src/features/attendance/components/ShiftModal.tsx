import { Form, Input, InputNumber, Modal, Select, Switch, TimePicker } from 'antd';
import type { FormInstance } from 'antd';
import type { Dayjs } from 'dayjs';
import { useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { fromTime, TIME_FORMAT, toTime } from '../../../shared/ui/dates';
import { useNotify } from '../../../shared/ui/useNotify';
import { useSaveShift, type Shift, type ShiftRequest } from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';
import { DEFAULT_WEEK, fromSessions, toSessions, type DayPlan } from './weeklySessions';

const DAY_PLANS: DayPlan[] = ['FULL', 'MORNING', 'AFTERNOON', 'OFF'];

interface ShiftForm {
  name: string;
  startTime: Dayjs | undefined;
  endTime: Dayjs | undefined;
  breakMinutes: number;
  lateGraceMinutes: number;
  earlyLeaveGraceMinutes: number;
  /** TASK-036: weekly morning / afternoon sessions instead of every day except company days off. */
  weekly: boolean;
  morning: [Dayjs | undefined, Dayjs | undefined];
  afternoon: [Dayjs | undefined, Dayjs | undefined];
  days: DayPlan[];
}

function weekValues(
  shift: Shift | null,
): Pick<ShiftForm, 'weekly' | 'morning' | 'afternoon' | 'days'> {
  const plan = shift ? fromSessions(shift.sessions) : DEFAULT_WEEK;
  const week = plan ?? DEFAULT_WEEK;
  return {
    weekly: plan !== undefined,
    morning: [fromTime(week.morning[0]), fromTime(week.morning[1])],
    afternoon: [fromTime(week.afternoon[0]), fromTime(week.afternoon[1])],
    days: [...week.days],
  };
}

function initialValues(shift: Shift | null): ShiftForm {
  if (!shift) {
    return {
      name: '',
      startTime: fromTime('08:00'),
      endTime: fromTime('17:00'),
      breakMinutes: 60,
      lateGraceMinutes: 0,
      earlyLeaveGraceMinutes: 0,
      ...weekValues(null),
    };
  }
  return {
    name: shift.name,
    startTime: fromTime(shift.startTime),
    endTime: fromTime(shift.endTime),
    breakMinutes: shift.breakMinutes,
    lateGraceMinutes: shift.lateGraceMinutes,
    earlyLeaveGraceMinutes: shift.earlyLeaveGraceMinutes,
    ...weekValues(shift),
  };
}

function HalfRanges(): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="grid grid-cols-2 gap-x-4">
      {(['morning', 'afternoon'] as const).map((half) => (
        <Form.Item
          key={half}
          name={half}
          label={t(`attendance.shifts.${half}`)}
          rules={[{ required: true }]}
        >
          <TimePicker.RangePicker
            className="w-full"
            format={TIME_FORMAT}
            minuteStep={5}
            needConfirm={false}
          />
        </Form.Item>
      ))}
    </div>
  );
}

function DayPlanGrid(): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="grid grid-cols-4 gap-x-3">
      {Array.from({ length: 7 }, (_, index) => {
        const label = t(`attendance.shifts.dow.${String(index + 1)}`);
        return (
          <Form.Item key={index} name={['days', index]} label={label}>
            <Select
              aria-label={label}
              options={DAY_PLANS.map((plan) => ({
                value: plan,
                label: t(`attendance.shifts.plan.${plan}`),
              }))}
            />
          </Form.Item>
        );
      })}
    </div>
  );
}

/** Weekly plan: shared morning / afternoon hours and what each weekday works (TASK-036 AC23). */
function WeekFields(): ReactElement {
  const { t } = useTranslation();
  const weekly = Form.useWatch<boolean>('weekly');
  return (
    <>
      <Form.Item
        name="weekly"
        label={t('attendance.shifts.weekly')}
        tooltip={t('attendance.shifts.weeklyHint')}
        valuePropName="checked"
      >
        <Switch />
      </Form.Item>
      {weekly && (
        <>
          <HalfRanges />
          <DayPlanGrid />
        </>
      )}
    </>
  );
}

/** Request body of the dialog values; weekly sessions only when the weekly plan is on. */
function toBody(values: ShiftForm, shift: Shift | null): ShiftRequest {
  const { weekly, morning, afternoon, days, ...fields } = values;
  const time = (value: Dayjs | undefined): string => toTime(value) ?? '';
  return {
    ...fields,
    name: values.name.trim(),
    startTime: time(values.startTime),
    endTime: time(values.endTime),
    sessions: weekly
      ? toSessions({
          morning: [time(morning[0]), time(morning[1])],
          afternoon: [time(afternoon[0]), time(afternoon[1])],
          days,
        })
      : [],
    version: shift?.version,
  };
}

/** Break and late / early grace in whole minutes. */
function MinuteFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="breakMinutes"
        label={t('attendance.shifts.breakMinutes')}
        tooltip={t('attendance.shifts.breakHint')}
        rules={[{ required: true }]}
      >
        <InputNumber className="w-full" min={0} max={720} precision={0} />
      </Form.Item>
      <div className="grid grid-cols-2 gap-x-4">
        <Form.Item
          name="lateGraceMinutes"
          label={t('attendance.shifts.lateGrace')}
          tooltip={t('attendance.shifts.lateGraceHint')}
          rules={[{ required: true }]}
        >
          <InputNumber className="w-full" min={0} max={120} precision={0} />
        </Form.Item>
        <Form.Item
          name="earlyLeaveGraceMinutes"
          label={t('attendance.shifts.earlyGrace')}
          tooltip={t('attendance.shifts.earlyGraceHint')}
          rules={[{ required: true }]}
        >
          <InputNumber className="w-full" min={0} max={120} precision={0} />
        </Form.Item>
      </div>
    </>
  );
}

function ShiftFields({
  form,
  shift,
}: {
  form: FormInstance<ShiftForm>;
  shift: Shift | null;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Form form={form} layout="vertical" initialValues={initialValues(shift)}>
      <Form.Item
        name="name"
        label={t('attendance.shifts.name')}
        rules={[
          { required: true, whitespace: true, message: t('attendance.shifts.nameRequired') },
          { max: 120 },
        ]}
      >
        <Input maxLength={120} showCount />
      </Form.Item>
      <div className="grid grid-cols-2 gap-x-4">
        <Form.Item
          name="startTime"
          label={t('attendance.shifts.start')}
          tooltip={t('attendance.shifts.timeHint')}
          rules={[{ required: true }]}
        >
          <TimePicker className="w-full" format={TIME_FORMAT} minuteStep={5} needConfirm={false} />
        </Form.Item>
        <Form.Item
          name="endTime"
          label={t('attendance.shifts.end')}
          tooltip={t('attendance.shifts.timeHint')}
          rules={[{ required: true }]}
        >
          <TimePicker className="w-full" format={TIME_FORMAT} minuteStep={5} needConfirm={false} />
        </Form.Item>
      </div>
      <MinuteFields />
      <WeekFields />
    </Form>
  );
}

interface ShiftModalProps {
  companyId: string;
  /** The shift to edit, or `null` to create one. */
  shift: Shift | null;
  onClose: () => void;
}

/** Create / edit dialog of a work shift (US-19): times, break and late / early grace in minutes. */
export function ShiftModal({ companyId, shift, onClose }: ShiftModalProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<ShiftForm>();
  const save = useSaveShift();
  const submitting = useRef(false);

  const submit = async (): Promise<void> => {
    if (submitting.current || save.isPending) {
      return;
    }
    submitting.current = true;
    const values = await form.validateFields().catch(() => null);
    if (!values) {
      submitting.current = false;
      return;
    }
    save.mutate(
      { companyId, id: shift?.id, body: toBody(values, shift) },
      {
        onSuccess: () => {
          notify.success('attendance.done.shift');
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
      title={t(shift ? 'attendance.shifts.modalEdit' : 'attendance.shifts.modalAdd')}
      okText={t('attendance.shifts.save')}
      cancelText={t('common.cancel')}
      okButtonProps={{ loading: save.isPending }}
      onCancel={onClose}
      onOk={() => {
        void submit();
      }}
    >
      <ErrorAlert error={save.error} />
      <ShiftFields form={form} shift={shift} />
    </Modal>
  );
}
