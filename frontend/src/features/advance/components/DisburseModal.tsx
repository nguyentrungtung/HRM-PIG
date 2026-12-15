import { DatePicker, Form, Input, Modal, Select } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import { useNotify } from '../../../shared/ui/useNotify';
import { advanceErrorKey } from '../api/errors';
import {
  PAYMENT_METHODS,
  useDisburseAdvance,
  type AdvanceDetail,
  type PaymentMethod,
} from '../api/useAdvances';
import { ErrorAlert } from './ErrorAlert';

interface FormValues {
  amount: number;
  method: PaymentMethod;
  disbursedDate: Dayjs;
  note?: string;
}

function DisburseFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="amount"
        label={t('advance.disburse.amount')}
        rules={[
          { required: true, message: t('access.required') },
          { type: 'number', min: 1, message: t('advance.create.amountInvalid') },
        ]}
      >
        <MoneyInput min={1} step={10000} />
      </Form.Item>
      <Form.Item
        name="method"
        label={t('advance.disburse.method')}
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Select
          options={PAYMENT_METHODS.map((method) => ({
            value: method,
            label: t(`advance.paymentMethods.${method}`),
          }))}
        />
      </Form.Item>
      <Form.Item
        name="disbursedDate"
        label={t('advance.disburse.disbursedDate')}
        rules={[{ required: true, message: t('access.required') }]}
      >
        <DatePicker className="w-full" format="DD/MM/YYYY" />
      </Form.Item>
      <Form.Item name="note" label={t('advance.disburse.note')}>
        <Input.TextArea rows={2} maxLength={500} />
      </Form.Item>
    </>
  );
}

function useDisburseForm(advance: AdvanceDetail, open: boolean, onClose: () => void) {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<FormValues>();
  const disburse = useDisburseAdvance(advance.id);
  useEffect(() => {
    if (open) {
      form.setFieldsValue({
        amount: advance.requestedAmount,
        method: 'BANK_TRANSFER',
        disbursedDate: dayjs(),
      });
    }
  }, [advance.requestedAmount, form, open]);
  const handleFinish = async (values: FormValues): Promise<void> => {
    try {
      await disburse.mutateAsync({
        version: advance.version,
        amount: Math.round(values.amount),
        method: values.method,
        disbursedDate: values.disbursedDate.format('YYYY-MM-DD'),
        note: values.note?.trim() ?? undefined,
      });
      notify.success(t('advance.disburse.success'));
      onClose();
    } catch (err) {
      notify.error(t(advanceErrorKey(err as Error)));
    }
  };
  return { form, disburse, handleFinish };
}

export function DisburseModal({
  advance,
  open,
  onClose,
}: {
  advance: AdvanceDetail;
  open: boolean;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const { form, disburse, handleFinish } = useDisburseForm(advance, open, onClose);
  return (
    <Modal
      open={open}
      title={t('advance.disburse.title')}
      okText={t('advance.disburse.submit')}
      cancelText={t('common.cancel')}
      confirmLoading={disburse.isPending}
      onCancel={onClose}
      onOk={() => {
        form.submit();
      }}
      destroyOnHidden
    >
      <ErrorAlert error={disburse.error} />
      <Form
        form={form}
        layout="vertical"
        onFinish={(v) => {
          void handleFinish(v);
        }}
      >
        <DisburseFields />
      </Form>
    </Modal>
  );
}
