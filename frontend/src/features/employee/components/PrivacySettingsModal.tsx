import { Alert, Button, Form, InputNumber, Modal, Skeleton } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import {
  usePrivacySettings,
  useUpdatePrivacySettings,
  type PrivacySettingsResponse,
} from '../api/useReidentify';

interface Props {
  companyId: string;
  open: boolean;
  onClose: () => void;
}

interface SettingsFormValues {
  pseudonymizeAfterYears: number;
}

function PrivacySettingsForm({
  data,
  loading,
  onSubmit,
  onCancel,
}: {
  data: PrivacySettingsResponse;
  loading: boolean;
  onSubmit: (values: SettingsFormValues) => Promise<void>;
  onCancel: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const [form] = Form.useForm<SettingsFormValues>();

  useEffect(() => {
    form.setFieldsValue({ pseudonymizeAfterYears: data.pseudonymizeAfterYears });
  }, [data.pseudonymizeAfterYears, form]);

  return (
    <Form
      form={form}
      layout="vertical"
      initialValues={{ pseudonymizeAfterYears: data.pseudonymizeAfterYears }}
      onFinish={(values) => {
        void onSubmit(values);
      }}
    >
      <p className="mb-3 text-sm text-slate-600">{t('employee.privacy.yearsHint')}</p>
      <Form.Item
        name="pseudonymizeAfterYears"
        label={t('employee.privacy.yearsLabel')}
        rules={[
          { required: true, message: t('employee.privacy.yearsRange') },
          { type: 'number', min: 1, max: 100, message: t('employee.privacy.yearsRange') },
        ]}
      >
        <InputNumber
          aria-label={t('employee.privacy.yearsLabel')}
          min={1}
          max={100}
          precision={0}
          className="w-full"
        />
      </Form.Item>
      <div className="flex justify-end gap-2">
        <Button onClick={onCancel}>{t('employee.privacy.cancel')}</Button>
        <Button type="primary" htmlType="submit" loading={loading}>
          {t('employee.privacy.save')}
        </Button>
      </div>
    </Form>
  );
}

/** Configure the automatic weekly pseudonymization retention threshold (1–100 years). */
export function PrivacySettingsModal({ companyId, open, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const inFlightRef = useRef(false);
  const settings = usePrivacySettings(companyId, open);
  const update = useUpdatePrivacySettings(companyId);

  const submit = async (values: SettingsFormValues): Promise<void> => {
    if (inFlightRef.current || !settings.data) {
      return;
    }
    inFlightRef.current = true;
    try {
      await update.mutateAsync({
        pseudonymizeAfterYears: values.pseudonymizeAfterYears,
        version: settings.data.version,
      });
      notify.success('employee.privacy.saved');
      onClose();
    } catch {
      // handled via update.error Alert
    } finally {
      inFlightRef.current = false;
    }
  };

  const error = settings.error ?? update.error;

  return (
    <Modal
      open={open}
      title={t('employee.privacy.modalTitle')}
      footer={null}
      onCancel={onClose}
      destroyOnHidden
    >
      {error && <Alert className="mb-3" type="error" showIcon title={t(errorKey(error))} />}
      {settings.isLoading && <Skeleton active paragraph={{ rows: 2 }} />}
      {settings.data && (
        <PrivacySettingsForm
          data={settings.data}
          loading={update.isPending}
          onSubmit={submit}
          onCancel={onClose}
        />
      )}
    </Modal>
  );
}
