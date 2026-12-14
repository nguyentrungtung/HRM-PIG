import { Form, InputNumber, Modal } from 'antd';
import { useEffect, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { advanceErrorKey } from '../api/errors';
import { useAdvanceSettings, useUpdateAdvanceSettings } from '../api/useAdvances';
import { ErrorAlert } from './ErrorAlert';

function SettingsField(): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.Item
      name="settlementDays"
      label={t('advance.settings.deadlineDays')}
      rules={[
        { required: true, message: t('access.required') },
        { type: 'number', min: 1, max: 365 },
      ]}
    >
      <InputNumber className="w-full" min={1} max={365} />
    </Form.Item>
  );
}

export function AdvanceSettingsModal({
  companyId,
  open,
  onClose,
}: {
  companyId: string;
  open: boolean;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<{ settlementDays: number }>();
  const settings = useAdvanceSettings(open ? companyId : undefined);
  const update = useUpdateAdvanceSettings(companyId);

  useEffect(() => {
    if (open && settings.data) {
      form.setFieldsValue({ settlementDays: settings.data.settlementDays });
    }
  }, [form, open, settings.data]);

  const handleFinish = async (values: { settlementDays: number }): Promise<void> => {
    try {
      await update.mutateAsync({
        settlementDays: Math.round(values.settlementDays),
        version: settings.data?.version,
      });
      notify.success(t('advance.settings.saved'));
      onClose();
    } catch (err) {
      notify.error(t(advanceErrorKey(err as Error)));
    }
  };

  return (
    <Modal
      open={open}
      title={t('advance.settings.title')}
      okText={t('advance.settings.save')}
      cancelText={t('common.actions.cancel')}
      confirmLoading={update.isPending}
      onCancel={onClose}
      onOk={() => {
        form.submit();
      }}
      destroyOnHidden
    >
      <ErrorAlert error={update.error ?? settings.error} />
      <Form
        form={form}
        layout="vertical"
        onFinish={(v) => {
          void handleFinish(v);
        }}
      >
        <SettingsField />
      </Form>
    </Modal>
  );
}
