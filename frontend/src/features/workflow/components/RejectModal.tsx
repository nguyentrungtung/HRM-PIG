import { Form, Input, Modal } from 'antd';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

interface RejectModalProps {
  open: boolean;
  loading: boolean;
  onCancel: () => void;
  onConfirm: (reason: string) => Promise<void>;
}

/** Prompts for the mandatory rejection reason (BR-11, AC6). */
export function RejectModal({
  open,
  loading,
  onCancel,
  onConfirm,
}: RejectModalProps): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<{ reason: string }>();

  useEffect(() => {
    if (!open) {
      form.resetFields();
    }
  }, [open, form]);

  const handleOk = async (): Promise<void> => {
    try {
      const { reason } = await form.validateFields();
      await onConfirm(reason.trim());
    } catch {
      // Form.Item displays the validation error inline
    }
  };

  return (
    <Modal
      open={open}
      title={t('workflow.requests.rejectTitle')}
      okText={t('workflow.requests.reject')}
      cancelText={t('workflow.cancel')}
      okButtonProps={{ danger: true, loading }}
      onCancel={onCancel}
      onOk={() => {
        void handleOk();
      }}
    >
      <Form form={form} layout="vertical">
        <Form.Item
          name="reason"
          label={t('workflow.requests.rejectReason')}
          rules={[
            {
              required: true,
              whitespace: true,
              message: t('workflow.requests.rejectReasonRequired'),
            },
          ]}
        >
          <Input.TextArea
            rows={3}
            maxLength={500}
            showCount
            placeholder={t('workflow.requests.rejectReasonPlaceholder')}
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
