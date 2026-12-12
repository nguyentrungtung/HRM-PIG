import { Form, Input, InputNumber, List, Modal, Typography } from 'antd';
import type { FormInstance } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { useAdjustLeave, useLeaveAdjustments, type LeaveBalance } from '../api/useLeave';
import { ErrorAlert } from './ErrorAlert';

interface AdjustForm {
  deltaDays: number;
  reason: string;
}

function AdjustFormFields({ form }: { form: FormInstance<AdjustForm> }): ReactElement {
  const { t } = useTranslation();
  return (
    <Form form={form} layout="vertical">
      <Form.Item
        name="deltaDays"
        label={t('leave.adjust.delta')}
        rules={[{ required: true, message: t('leave.adjust.deltaRequired') }]}
      >
        <InputNumber step={0.5} min={-365} max={365} />
      </Form.Item>
      <Form.Item
        name="reason"
        label={t('leave.adjust.reason')}
        rules={[{ required: true, whitespace: true, message: t('leave.adjust.reasonRequired') }]}
      >
        <Input.TextArea rows={2} maxLength={500} showCount />
      </Form.Item>
    </Form>
  );
}

function AdjustHistory({
  companyId,
  balance,
}: {
  companyId: string;
  balance: LeaveBalance | null;
}): ReactElement {
  const { t } = useTranslation();
  const history = useLeaveAdjustments(companyId, balance?.employeeId, balance?.year ?? 0);
  return (
    <>
      <Typography.Text strong>{t('leave.adjust.history')}</Typography.Text>
      <List
        size="small"
        loading={history.isLoading}
        locale={{ emptyText: t('leave.adjust.noHistory') }}
        dataSource={history.data ?? []}
        renderItem={(item) => (
          <List.Item>
            {`${item.deltaDays > 0 ? '+' : ''}${String(item.deltaDays)} — ${item.reason}`}
          </List.Item>
        )}
      />
    </>
  );
}

interface AdjustModalProps {
  companyId: string;
  balance: LeaveBalance | null;
  onClose: () => void;
}

/** Manual balance adjustment: a signed number of days (0.5 steps) and a mandatory reason (US-18 AC6). */
export function AdjustModal({ companyId, balance, onClose }: AdjustModalProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<AdjustForm>();
  const adjust = useAdjustLeave(companyId);
  const submitting = useRef(false);

  useEffect(() => {
    if (balance === null) {
      submitting.current = false;
      form.resetFields();
      adjust.reset();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- reset only when the dialog closes
  }, [balance, form]);

  const submit = async (): Promise<void> => {
    if (submitting.current || adjust.isPending || !balance) {
      return;
    }
    submitting.current = true;
    const values = await form.validateFields().catch(() => null);
    if (!values) {
      submitting.current = false;
      return;
    }
    const body = { year: balance.year, deltaDays: values.deltaDays, reason: values.reason.trim() };
    adjust.mutate(
      { employeeId: balance.employeeId, body },
      {
        onSuccess: () => {
          notify.success('leave.done.adjust');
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
      open={balance !== null}
      title={t('leave.adjust.title', { name: balance?.employeeName ?? '' })}
      okText={t('leave.adjust.save')}
      cancelText={t('common.cancel')}
      okButtonProps={{ loading: adjust.isPending }}
      onCancel={onClose}
      onOk={() => {
        void submit();
      }}
    >
      <ErrorAlert error={adjust.error} />
      <AdjustFormFields form={form} />
      <AdjustHistory companyId={companyId} balance={balance} />
    </Modal>
  );
}
