import { Form, Input, InputNumber, Modal, TimePicker } from 'antd';
import type { FormInstance } from 'antd';
import type { Dayjs } from 'dayjs';
import { useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { fromTime, TIME_FORMAT, toTime } from '../../../shared/ui/dates';
import { useNotify } from '../../../shared/ui/useNotify';
import { useSaveShift, type Shift } from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';

interface ShiftForm {
  name: string;
  startTime: Dayjs | undefined;
  endTime: Dayjs | undefined;
  breakMinutes: number;
  lateGraceMinutes: number;
  earlyLeaveGraceMinutes: number;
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
    };
  }
  return {
    name: shift.name,
    startTime: fromTime(shift.startTime),
    endTime: fromTime(shift.endTime),
    breakMinutes: shift.breakMinutes,
    lateGraceMinutes: shift.lateGraceMinutes,
    earlyLeaveGraceMinutes: shift.earlyLeaveGraceMinutes,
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
      {
        companyId,
        id: shift?.id,
        body: {
          ...values,
          name: values.name.trim(),
          startTime: toTime(values.startTime) ?? '',
          endTime: toTime(values.endTime) ?? '',
          version: shift?.version,
        },
      },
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
