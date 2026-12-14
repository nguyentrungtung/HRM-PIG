import { Button, Card, Form, Input, InputNumber, Select, Space, Typography } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { useWorkingCompany } from '../../workspace';
import { useSubmitRequest } from '../api/useRequests';
import { useRequestTypes, type RequestType, type RequestTypeField } from '../api/useRequestTypes';
import { ErrorAlert } from '../components/ErrorAlert';

function fieldControl(field: RequestTypeField, t: TFunction): ReactElement {
  switch (field.type) {
    case 'NUMBER':
      return <InputNumber className="w-full" step={0.5} stringMode />;
    case 'SELECT':
      return (
        <Select
          options={field.options.map((opt) => ({ value: opt, label: opt }))}
          allowClear={!field.required}
        />
      );
    case 'DATE':
      return <Input placeholder={t('workflow.requests.dateHint')} />;
    case 'DATE_RANGE':
      return <Input placeholder={t('workflow.requests.dateRangeHint')} />;
    case 'FILE':
      return <Input disabled placeholder={t('workflow.requests.fileUnsupported')} />;
    case 'TEXT':
      return <Input.TextArea rows={2} maxLength={1000} />;
  }
}

function cleanValues(
  values: Record<string, string | number | undefined> | undefined,
): Record<string, string> {
  const cleaned: Record<string, string> = {};
  for (const [k, v] of Object.entries(values ?? {})) {
    if (v !== undefined) {
      const text = String(v).trim();
      if (text !== '') {
        cleaned[k] = text;
      }
    }
  }
  return cleaned;
}

function RequestFields({
  fields,
  t,
}: {
  fields: readonly RequestTypeField[];
  t: TFunction;
}): ReactElement {
  return (
    <>
      {fields.map((field) => (
        <Form.Item
          key={field.id}
          name={['values', field.id]}
          label={field.label}
          rules={
            field.required && field.type !== 'FILE'
              ? [{ required: true, message: t('workflow.required') }]
              : undefined
          }
        >
          {fieldControl(field, t)}
        </Form.Item>
      ))}
    </>
  );
}

function RequestFormCard({
  loading,
  activeTypes,
  selectedType,
  submitting,
  t,
  onTypeChange,
  onFinish,
  onCancel,
}: {
  loading: boolean;
  activeTypes: RequestType[];
  selectedType: RequestType | undefined;
  submitting: boolean;
  t: TFunction;
  onTypeChange: (value: string) => void;
  onFinish: (raw: {
    requestTypeId: string;
    values?: Record<string, string | number | undefined>;
  }) => void;
  onCancel: () => void;
}): ReactElement {
  const [form] = Form.useForm<{
    requestTypeId: string;
    values: Record<string, string | number | undefined>;
  }>();
  return (
    <Card loading={loading}>
      <Form form={form} layout="vertical" onFinish={onFinish}>
        <Form.Item
          name="requestTypeId"
          label={t('workflow.requests.type')}
          rules={[{ required: true, message: t('workflow.required') }]}
        >
          <Select<string>
            placeholder={t('workflow.requests.selectType')}
            onChange={(value) => {
              onTypeChange(value);
              form.setFieldValue('values', {});
            }}
            options={activeTypes.map((item) => ({ value: item.id, label: item.name }))}
          />
        </Form.Item>
        {selectedType && <RequestFields fields={selectedType.fields} t={t} />}
        <Space>
          <Button onClick={onCancel}>{t('workflow.cancel')}</Button>
          <Button type="primary" htmlType="submit" loading={submitting} disabled={!selectedType}>
            {t('workflow.requests.submit')}
          </Button>
        </Space>
      </Form>
    </Card>
  );
}

/** Dynamic request submission form built from the active request types (US-13). */
export function NewRequestPage(): ReactElement {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const notify = useNotify();
  const { companyId } = useWorkingCompany();
  const [selectedTypeId, setSelectedTypeId] = useState<string | undefined>(undefined);
  const types = useRequestTypes(companyId);
  const submit = useSubmitRequest(companyId);

  const activeTypes = (types.data ?? []).filter(
    (item) => item.status === 'ACTIVE' && item.templateCode !== 'ADVANCE_PURCHASE',
  );
  const selectedType = activeTypes.find((item) => item.id === selectedTypeId);

  const handleFinish = async (raw: {
    requestTypeId: string;
    values?: Record<string, string | number | undefined>;
  }): Promise<void> => {
    try {
      const created = await submit.mutateAsync({
        requestTypeId: raw.requestTypeId,
        values: cleanValues(raw.values),
      });
      notify.success(t('workflow.requests.done.submit'));
      void navigate(paths.request(created.id));
    } catch {
      // ErrorAlert renders the problem details
    }
  };

  return (
    <div className="max-w-2xl">
      <Typography.Title level={3} className="mb-4">
        {t('workflow.requests.newTitle')}
      </Typography.Title>
      <ErrorAlert error={types.error ?? submit.error} />
      <RequestFormCard
        loading={companyId === undefined || types.isLoading}
        activeTypes={activeTypes}
        selectedType={selectedType}
        submitting={submit.isPending}
        t={t}
        onTypeChange={setSelectedTypeId}
        onFinish={(values) => {
          void handleFinish(values);
        }}
        onCancel={() => {
          void navigate(paths.requests);
        }}
      />
    </div>
  );
}
