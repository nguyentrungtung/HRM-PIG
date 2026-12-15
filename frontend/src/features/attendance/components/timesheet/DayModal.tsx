import {
  Button,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Modal,
  Radio,
  Select,
  Switch,
  Typography,
} from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatDate } from '../../../../shared/ui/dates';
import { useNotify } from '../../../../shared/ui/useNotify';
import {
  useApplyLeave,
  useClearDay,
  useEditDay,
  type AttendanceSymbol,
  type DayTarget,
  type TimesheetDay,
  type TimesheetRow,
} from '../../api/useTimesheet';
import { ErrorAlert } from '../ErrorAlert';
import { absenceCodes, SETTABLE_CODES } from './symbols';

interface DayModalProps {
  companyId: string;
  month: string;
  row: TimesheetRow;
  day: TimesheetDay;
  legend: readonly AttendanceSymbol[];
  /** The month is a draft and the caller holds "Chấm công – Sửa". */
  editable: boolean;
  onClose: () => void;
}

interface EditValues {
  split: boolean;
  whole?: string;
  morning?: string;
  afternoon?: string;
  lateMinutes: number;
  earlyMinutes: number;
  reason: string;
}

function initialValues(day: TimesheetDay): EditValues {
  const codes = day.manual?.codes ?? [];
  return {
    split: codes.length === 2 && codes[0] !== codes[1],
    whole: codes[0],
    morning: codes[0],
    afternoon: codes[1],
    lateMinutes: day.manual?.lateMinutes ?? 0,
    earlyMinutes: day.manual?.earlyMinutes ?? 0,
    reason: '',
  };
}

function DayFacts({ day }: { day: TimesheetDay }): ReactElement {
  const { t } = useTranslation();
  const label = (key: string): string => t(`attendance.timesheet.day.${key}`);
  return (
    <Descriptions size="small" column={2} className="mb-4">
      <Descriptions.Item label={label('symbol')}>
        <Typography.Text strong>{day.symbol}</Typography.Text>
      </Descriptions.Item>
      <Descriptions.Item label={label('units')}>
        {day.workUnits} / {day.standardUnits}
      </Descriptions.Item>
      <Descriptions.Item label={label('late')}>{day.lateMinutes}</Descriptions.Item>
      <Descriptions.Item label={label('early')}>{day.earlyMinutes}</Descriptions.Item>
      <Descriptions.Item label={label('overtime')}>{day.overtimeHours}</Descriptions.Item>
      <Descriptions.Item label={label('leaveApplied')}>{day.leaveApplied}</Descriptions.Item>
      {day.flags.length > 0 && (
        <Descriptions.Item label={label('flags')} span={2}>
          {day.flags.map((flag) => t(`attendance.timesheet.flags.${flag}`)).join('; ')}
        </Descriptions.Item>
      )}
      {day.manual && (
        <Descriptions.Item label={label('manual')} span={2}>
          {t('attendance.timesheet.cell.manual', {
            by: day.manual.byName,
            reason: day.manual.reason,
          })}
        </Descriptions.Item>
      )}
    </Descriptions>
  );
}

/** "Áp dụng phép" (AC18): checked against the balance now, taken from it at close. */
function ApplyLeaveSwitch({ target, day }: { target: DayTarget; day: TimesheetDay }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const applyLeave = useApplyLeave();
  const toggle = (apply: boolean): void => {
    applyLeave.mutate(
      { ...target, apply },
      {
        onSuccess: () => {
          notify.success(`attendance.timesheet.done.${apply ? 'leaveTicked' : 'leaveUnticked'}`);
        },
      },
    );
  };
  return (
    <>
      <ErrorAlert error={applyLeave.error} />
      <div className="mb-2 flex items-center gap-3">
        <Switch
          id="apply-leave"
          checked={day.applyLeave}
          disabled={(day.manual ?? null) !== null}
          loading={applyLeave.isPending}
          onChange={toggle}
        />
        <label htmlFor="apply-leave">{t('attendance.timesheet.day.applyLeave')}</label>
      </div>
      <Typography.Paragraph type="secondary">
        {t('attendance.timesheet.day.applyLeaveHelp')}
      </Typography.Paragraph>
    </>
  );
}

function CodeFields({
  split,
  options,
}: {
  split: boolean;
  options: { value: string; label: string }[];
}): ReactElement {
  const { t } = useTranslation();
  const select = <Select options={options} showSearch={{ optionFilterProp: 'label' }} />;
  if (!split) {
    return (
      <Form.Item
        name="whole"
        label={t('attendance.timesheet.day.code')}
        rules={[{ required: true }]}
      >
        {select}
      </Form.Item>
    );
  }
  return (
    <div className="grid grid-cols-2 gap-3">
      <Form.Item
        name="morning"
        label={t('attendance.timesheet.day.morning')}
        rules={[{ required: true }]}
      >
        {select}
      </Form.Item>
      <Form.Item
        name="afternoon"
        label={t('attendance.timesheet.day.afternoon')}
        rules={[{ required: true }]}
      >
        {select}
      </Form.Item>
    </div>
  );
}

function codesOf(values: EditValues, twoSessions: boolean): string[] {
  return values.split && twoSessions
    ? [values.morning ?? '', values.afternoon ?? '']
    : [values.whole ?? ''];
}

function codeOptions(
  t: TFunction,
  legend: readonly AttendanceSymbol[],
): { value: string; label: string }[] {
  return [...SETTABLE_CODES, ...absenceCodes(legend)].map((code) => {
    const symbol = legend.find((item) => item.code === code)?.symbol ?? code;
    const meaning = t(`attendance.timesheet.codes.${code}`, { defaultValue: code });
    return { value: code, label: `${symbol} — ${meaning}` };
  });
}

function ModeField({ onSplit }: { onSplit: (split: boolean) => void }): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.Item name="split" label={t('attendance.timesheet.day.mode')}>
      <Radio.Group
        optionType="button"
        onChange={(event) => {
          onSplit(Boolean(event.target.value));
        }}
        options={[
          { value: false, label: t('attendance.timesheet.day.wholeDay') },
          { value: true, label: t('attendance.timesheet.day.bySession') },
        ]}
      />
    </Form.Item>
  );
}

function MinutesAndReason(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <div className="grid grid-cols-2 gap-3">
        <Form.Item name="lateMinutes" label={t('attendance.timesheet.day.late')}>
          <InputNumber min={0} max={1440} className="w-full" />
        </Form.Item>
        <Form.Item name="earlyMinutes" label={t('attendance.timesheet.day.early')}>
          <InputNumber min={0} max={1440} className="w-full" />
        </Form.Item>
      </div>
      <Form.Item
        name="reason"
        label={t('attendance.timesheet.day.reason')}
        rules={[{ required: true, whitespace: true }, { max: 500 }]}
      >
        <Input.TextArea rows={2} maxLength={500} />
      </Form.Item>
    </>
  );
}

/** Sets the day by hand with a reason (AC17), or drops the hand-set value. */
function ManualForm({
  target,
  day,
  legend,
  onClose,
}: {
  target: DayTarget;
  day: TimesheetDay;
  legend: readonly AttendanceSymbol[];
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const edit = useEditDay();
  const clear = useClearDay();
  const twoSessions = day.standardUnits >= 1;
  const [split, setSplit] = useState(initialValues(day).split);
  const done = (key: string) => () => {
    notify.success(`attendance.timesheet.done.${key}`);
    onClose();
  };
  const submit = (values: EditValues): void => {
    if (edit.isPending) {
      return;
    }
    const { lateMinutes, earlyMinutes } = values;
    const body = {
      codes: codesOf(values, twoSessions),
      lateMinutes,
      earlyMinutes,
      reason: values.reason.trim(),
    };
    edit.mutate({ ...target, body }, { onSuccess: done('edited') });
  };

  return (
    <Form<EditValues> layout="vertical" initialValues={initialValues(day)} onFinish={submit}>
      <ErrorAlert error={edit.error ?? clear.error} />
      <Typography.Title level={5}>{t('attendance.timesheet.day.editTitle')}</Typography.Title>
      {twoSessions && <ModeField onSplit={setSplit} />}
      <CodeFields split={split && twoSessions} options={codeOptions(t, legend)} />
      <MinutesAndReason />
      <div className="flex justify-end gap-2">
        {day.manual && (
          <Button
            loading={clear.isPending}
            onClick={() => {
              clear.mutate(target, { onSuccess: done('cleared') });
            }}
          >
            {t('attendance.timesheet.day.clear')}
          </Button>
        )}
        <Button onClick={onClose}>{t('attendance.timesheet.cancel')}</Button>
        <Button type="primary" htmlType="submit" loading={edit.isPending}>
          {t('attendance.timesheet.day.save')}
        </Button>
      </div>
    </Form>
  );
}

/**
 * One day of an employee (TASK-036 §3 F): what was computed, and for HR on a draft the hand-set value with a reason
 * (AC17) and the "Áp dụng phép" tick (AC18).
 */
export function DayModal({
  companyId,
  month,
  row,
  day,
  legend,
  editable,
  onClose,
}: DayModalProps): ReactElement {
  const { t } = useTranslation();
  const target: DayTarget = { companyId, month, employeeId: row.employeeId, date: day.date };
  return (
    <Modal
      open
      title={t('attendance.timesheet.day.title', {
        name: row.fullName,
        date: formatDate(day.date),
      })}
      onCancel={onClose}
      footer={null}
      width={560}
    >
      <DayFacts day={day} />
      {editable && (
        <>
          <ApplyLeaveSwitch target={target} day={day} />
          <ManualForm target={target} day={day} legend={legend} onClose={onClose} />
        </>
      )}
    </Modal>
  );
}
