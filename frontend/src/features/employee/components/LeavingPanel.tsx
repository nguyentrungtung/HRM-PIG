import { Alert, Button, DatePicker, Form, Input, Modal } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT, fromIsoDate } from '../../../shared/ui/dates';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { useLeaving, type Employee } from '../api/useEmployees';

interface Values {
  lastDay?: Dayjs;
  reason: string;
}

/** Last working day (not before the hire date) and reason (BR-41, TASK-023 AC15). */
function LeavingFields({ hired }: { hired: Dayjs }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="lastDay"
        label={t('employee.leaving.lastDay')}
        rules={[
          { required: true, message: t('employee.form.required') },
          {
            validator: (_rule, value: Dayjs | null | undefined) =>
              value?.isBefore(hired, 'day')
                ? Promise.reject(new Error(t('employee.leaving.beforeHire')))
                : Promise.resolve(),
          },
        ]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
      <Form.Item
        name="reason"
        label={t('employee.leaving.reason')}
        rules={[
          { required: true, whitespace: true, message: t('employee.form.required') },
          { max: 500 },
        ]}
      >
        <Input.TextArea maxLength={500} rows={2} showCount />
      </Form.Item>
    </>
  );
}

/** Records or moves the leaving of a working employee. */
function LeavingForm(props: { employee: Employee; onClose: () => void }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const leaving = useLeaving();
  const [form] = Form.useForm<Values>();
  const hired = dayjs(props.employee.hireDate);
  const submit = (values: Values): void => {
    const lastDay = values.lastDay?.format('YYYY-MM-DD') ?? '';
    leaving.mutate(
      { id: props.employee.id, body: { lastDay, reason: values.reason.trim() } },
      {
        onSuccess: () => {
          notify.success('employee.leaving.recorded');
          props.onClose();
        },
      },
    );
  };
  return (
    <Modal
      open
      title={t('employee.leaving.title', { name: props.employee.fullName })}
      okText={t('employee.leaving.save')}
      okButtonProps={{ danger: true }}
      cancelText={t('employee.form.cancel')}
      confirmLoading={leaving.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={props.onClose}
      destroyOnHidden
    >
      <p className="mb-4 text-text-muted">{t('employee.leaving.hint')}</p>
      {leaving.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(leaving.error))} />
      )}
      <Form<Values>
        form={form}
        layout="vertical"
        onFinish={submit}
        initialValues={{
          lastDay: fromIsoDate(props.employee.leavingOn),
          reason: props.employee.leavingReason ?? '',
        }}
      >
        <LeavingFields hired={hired} />
      </Form>
    </Modal>
  );
}

/** Asks, then withdraws a recorded leaving (TASK-023 AC8). */
function useCancelLeaving(employee: Employee): () => void {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  const leaving = useLeaving();
  return () => {
    confirm({
      title: t('employee.leaving.cancelConfirm', { name: employee.fullName }),
      description: t('employee.leaving.cancelDescription'),
      confirmText: t('employee.leaving.cancel'),
      tone: 'primary',
      onConfirm: async () => {
        try {
          await leaving.mutateAsync({ id: employee.id, body: null });
          notify.success('employee.leaving.cancelled');
        } catch (error) {
          notify.error(errorKey(error as Error));
        }
      },
    });
  };
}

/** "Record" (or "change" and "cancel" once recorded) for editors while the employee still works. */
function LeavingActions(props: {
  employee: Employee;
  recorded: boolean;
  onRecord: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const cancel = useCancelLeaving(props.employee);
  return (
    <div className="flex gap-2">
      <Button size="small" danger={!props.recorded} onClick={props.onRecord}>
        {props.recorded ? t('employee.leaving.change') : t('employee.leaving.record')}
      </Button>
      {props.recorded && (
        <Button size="small" onClick={cancel}>
          {t('employee.leaving.cancel')}
        </Button>
      )}
    </div>
  );
}

/** The recorded last working day: planned while the employee works, past once they left. */
function LeavingNotice(props: { employee: Employee; actions: ReactElement | null }): ReactElement {
  const { t } = useTranslation();
  const { employee } = props;
  const date = dayjs(employee.leavingOn).format(DATE_FORMAT);
  const working = employee.status === 'ACTIVE';
  return (
    <Alert
      type={working ? 'warning' : 'info'}
      showIcon
      title={t(working ? 'employee.leaving.planned' : 'employee.leaving.left', { date })}
      description={employee.leavingReason}
      action={props.actions}
    />
  );
}

/**
 * Leaving of one record (BR-41, TASK-023, TASK-058): the last working day once recorded, and for editors "record /
 * change" and "cancel" while the employee still works.
 */
export function LeavingPanel(props: { employee: Employee; canEdit: boolean }): ReactElement | null {
  const [open, setOpen] = useState(false);
  const { employee } = props;
  const recorded = Boolean(employee.leavingOn);
  const actions =
    props.canEdit && employee.status === 'ACTIVE' ? (
      <LeavingActions
        employee={employee}
        recorded={recorded}
        onRecord={() => {
          setOpen(true);
        }}
      />
    ) : null;
  if (!recorded && !actions) {
    return null;
  }
  return (
    <div className="mb-4">
      {recorded ? <LeavingNotice employee={employee} actions={actions} /> : actions}
      {open && (
        <LeavingForm
          employee={employee}
          onClose={() => {
            setOpen(false);
          }}
        />
      )}
    </div>
  );
}
