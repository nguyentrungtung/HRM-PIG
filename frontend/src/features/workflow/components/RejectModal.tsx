import { Form, Input, Modal } from 'antd';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';

interface RejectModalProps {
  /** `revoke`: HR takes back an approved request (TASK-036 AC36). */
  mode?: 'reject' | 'revoke';
  open: boolean;
  loading: boolean;
  onCancel: () => void;
  onConfirm: (reason: string) => Promise<void>;
}

/** Prompts for the mandatory reason of a rejection (BR-11, AC6) or a revocation (AC36). */
export function RejectModal({
  mode = 'reject',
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
      title={t(`workflow.requests.${mode}Title`)}
      okText={t(`workflow.requests.${mode}`)}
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
          label={t(`workflow.requests.${mode}Reason`)}
          rules={[
            {
              required: true,
              whitespace: true,
              message: t(`workflow.requests.${mode}ReasonRequired`),
            },
          ]}
        >
          <Input.TextArea
            rows={3}
            maxLength={500}
            showCount
            placeholder={t(`workflow.requests.${mode}ReasonPlaceholder`)}
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
