import { Alert, DatePicker, Form, Input, Modal, Select } from 'antd';
import type { Dayjs } from 'dayjs';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { MoneyInput } from '../../../shared/ui/MoneyInput';
import { useNotify } from '../../../shared/ui/useNotify';
import { advanceErrorKey } from '../api/errors';
import {
  ADVANCE_CATEGORIES,
  useSubmitAdvance,
  useUnsettledSummary,
  type AdvanceCategory,
  type AdvanceDetail,
} from '../api/useAdvances';
import { ErrorAlert } from './ErrorAlert';
import { formatVnd } from './format';

interface FormValues {
  category: AdvanceCategory;
  requestedAmount: number;
  purpose: string;
  neededDate?: Dayjs;
  note?: string;
}

function AdvanceCreateFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="category"
        label={t('advance.create.category')}
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Select
          options={ADVANCE_CATEGORIES.map((category) => ({
            value: category,
            label: t(`advance.categories.${category}`),
          }))}
        />
      </Form.Item>
      <Form.Item
        name="requestedAmount"
        label={t('advance.create.amount')}
        rules={[
          { required: true, message: t('access.required') },
          { type: 'number', min: 1, message: t('advance.create.amountInvalid') },
        ]}
      >
        <MoneyInput min={1} step={10000} />
      </Form.Item>
      <Form.Item
        name="purpose"
        label={t('advance.create.purpose')}
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Input.TextArea rows={3} maxLength={1000} />
      </Form.Item>
      <Form.Item name="neededDate" label={t('advance.create.neededBy')}>
        <DatePicker className="w-full" format="DD/MM/YYYY" />
      </Form.Item>
      <Form.Item name="note" label={t('advance.create.note')}>
        <Input.TextArea rows={2} maxLength={1000} />
      </Form.Item>
    </>
  );
}

function UnsettledBanner({
  companyId,
  open,
}: {
  companyId: string;
  open: boolean;
}): ReactElement | null {
  const { t } = useTranslation();
  const unsettled = useUnsettledSummary(companyId, open);
  if (!unsettled.data || unsettled.data.count <= 0) return null;
  return (
    <Alert
      type="warning"
      showIcon
      className="mb-4"
      title={t('advance.create.unsettledWarning', {
        count: unsettled.data.count,
        amount: formatVnd(unsettled.data.totalDisbursed),
      })}
    />
  );
}

export function AdvanceCreateModal({
  companyId,
  open,
  onClose,
  onCreated,
}: {
  companyId: string;
  open: boolean;
  onClose: () => void;
  onCreated: (created: AdvanceDetail) => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<FormValues>();
  const submit = useSubmitAdvance(companyId);

  const handleFinish = async (values: FormValues): Promise<void> => {
    try {
      const created = await submit.mutateAsync({
        category: values.category,
        requestedAmount: Math.round(values.requestedAmount),
        purpose: values.purpose.trim(),
        neededDate: values.neededDate ? values.neededDate.format('YYYY-MM-DD') : undefined,
        note: values.note?.trim() ?? undefined,
      });
      notify.success(t('advance.create.created'));
      form.resetFields();
      onCreated(created);
    } catch (err) {
      notify.error(t(advanceErrorKey(err as Error)));
    }
  };

  return (
    <Modal
      open={open}
      title={t('advance.create.title')}
      okText={t('advance.create.submit')}
      cancelText={t('common.cancel')}
      confirmLoading={submit.isPending}
      onCancel={onClose}
      onOk={() => {
        form.submit();
      }}
      destroyOnHidden
    >
      <ErrorAlert error={submit.error} />
      <UnsettledBanner companyId={companyId} open={open} />
      <Form
        form={form}
        layout="vertical"
        initialValues={{ category: 'STATIONERY' as AdvanceCategory }}
        onFinish={(values) => {
          void handleFinish(values);
        }}
      >
        <AdvanceCreateFields />
      </Form>
    </Modal>
  );
}
