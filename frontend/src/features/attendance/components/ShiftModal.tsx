import { Form, Input, InputNumber, Modal } from 'antd';
import type { FormInstance } from 'antd';
import { useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useSaveShift, type Shift } from '../api/useAttendance';
import { ErrorAlert } from './ErrorAlert';

interface ShiftForm {
  name: string;
  startTime: string;
  endTime: string;
  breakMinutes: number;
  lateGraceMinutes: number;
  earlyLeaveGraceMinutes: number;
}

const hhmm = (time: string): string => time.slice(0, 5);

function initialValues(shift: Shift | null): ShiftForm {
  if (!shift) {
    return {
      name: '',
      startTime: '08:00',
      endTime: '17:00',
      breakMinutes: 60,
      lateGraceMinutes: 0,
      earlyLeaveGraceMinutes: 0,
    };
  }
  return {
    name: shift.name,
    startTime: hhmm(shift.startTime),
    endTime: hhmm(shift.endTime),
    breakMinutes: shift.breakMinutes,
    lateGraceMinutes: shift.lateGraceMinutes,
    earlyLeaveGraceMinutes: shift.earlyLeaveGraceMinutes,
  };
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
        rules={[{ required: true, whitespace: true, message: t('attendance.shifts.nameRequired') }]}
      >
        <Input maxLength={120} />
      </Form.Item>
      <Form.Item name="startTime" label={t('attendance.shifts.start')} rules={[{ required: true }]}>
        <Input type="time" />
      </Form.Item>
      <Form.Item name="endTime" label={t('attendance.shifts.end')} rules={[{ required: true }]}>
        <Input type="time" />
      </Form.Item>
      <Form.Item name="breakMinutes" label={t('attendance.shifts.breakMinutes')}>
        <InputNumber min={0} max={720} />
      </Form.Item>
      <Form.Item name="lateGraceMinutes" label={t('attendance.shifts.lateGrace')}>
        <InputNumber min={0} max={120} />
      </Form.Item>
      <Form.Item name="earlyLeaveGraceMinutes" label={t('attendance.shifts.earlyGrace')}>
        <InputNumber min={0} max={120} />
      </Form.Item>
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
        body: { ...values, name: values.name.trim(), version: shift?.version },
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
