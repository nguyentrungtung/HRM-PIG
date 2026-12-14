import { DatePicker, Form, Input, Modal } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { DATE_FORMAT } from '../../../shared/ui/dates';
import { notBeforeDay } from '../../../shared/ui/formRules';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import { useTerminateContract, type Contract, type TerminationRequest } from '../api/useContracts';

interface Values {
  terminatedOn?: Dayjs;
  reason: string;
}

function toRequest(values: Values, version: number): TerminationRequest {
  return {
    terminatedOn: values.terminatedOn ? values.terminatedOn.format('YYYY-MM-DD') : '',
    reason: values.reason.trim(),
    version,
  };
}

/** Last day (not before the contract start) and reason. */
function TerminateFields({ startDate }: { startDate: string }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="terminatedOn"
        label={t('employee.contracts.terminatedOn')}
        rules={[
          { required: true, message: t('employee.form.required') },
          notBeforeDay(dayjs(startDate), t),
        ]}
      >
        <DatePicker className="w-full" format={DATE_FORMAT} />
      </Form.Item>
      <Form.Item
        name="reason"
        label={t('employee.contracts.reason')}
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

/** Ends a running contract early, with the day and the reason (US-07). */
export function TerminateContractForm(props: {
  contract: Contract;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<Values>();
  const terminate = useTerminateContract();
  const submit = (values: Values): void => {
    terminate.mutate(
      { id: props.contract.id, body: toRequest(values, props.contract.version) },
      {
        onSuccess: () => {
          notify.success('employee.contracts.terminated');
          props.onClose();
        },
        onError: (error) => {
          notify.error(errorKey(error));
        },
      },
    );
  };
  return (
    <Modal
      open
      title={t('employee.contracts.terminateTitle', { number: props.contract.number })}
      okText={t('employee.contracts.terminate')}
      okButtonProps={{ danger: true }}
      cancelText={t('employee.form.cancel')}
      confirmLoading={terminate.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={props.onClose}
      destroyOnHidden
    >
      <Form<Values> form={form} layout="vertical" onFinish={submit}>
        <TerminateFields startDate={props.contract.startDate} />
      </Form>
    </Modal>
  );
}
