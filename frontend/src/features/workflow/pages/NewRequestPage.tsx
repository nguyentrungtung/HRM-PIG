import {
  Button,
  Card,
  DatePicker,
  Form,
  Input,
  InputNumber,
  Select,
  Space,
  Typography,
  type FormRule,
} from 'antd';
import type { Dayjs } from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { DATE_FORMAT, toIsoDate, toIsoRange } from '../../../shared/ui/dates';
import { richTextMax } from '../../../shared/ui/formRules';
import { RichTextDisplay } from '../../../shared/ui/RichTextDisplay';
import { RichTextInput } from '../../../shared/ui/RichTextInput';
import { useNotify } from '../../../shared/ui/useNotify';
import { useWorkingCompany } from '../../workspace';
import { useSubmitRequest } from '../api/useRequests';
import { useRequestTypes, type RequestType, type RequestTypeField } from '../api/useRequestTypes';
import { ErrorAlert } from '../components/ErrorAlert';

/** Most visible characters of a TEXT field (its HTML is cleaned and stored by the server, TASK-062). */
const TEXT_MAX = 1000;
/** Loại đơn chỉ do hệ thống gửi (tạm ứng, đặt phòng họp) — không cho tạo tay. */
const SYSTEM_ONLY_TEMPLATES = new Set<string>(['ADVANCE_PURCHASE', 'MEETING_ROOM_BOOKING']);

type FieldValue = string | number | Dayjs | [Dayjs | null, Dayjs | null] | null | undefined;
type FieldValues = Record<string, FieldValue>;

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
      return <DatePicker className="w-full" format={DATE_FORMAT} />;
    case 'DATE_RANGE':
      return <DatePicker.RangePicker className="w-full" format={DATE_FORMAT} />;
    case 'FILE':
      return <Input disabled placeholder={t('workflow.requests.fileUnsupported')} />;
    case 'TEXT':
      return <RichTextInput max={TEXT_MAX} ariaLabel={field.label} />;
  }
}

function fieldRules(field: RequestTypeField, t: TFunction): FormRule[] {
  const rules: FormRule[] = [];
  if (field.required && field.type !== 'FILE') {
    rules.push({ required: true, message: t('workflow.required') });
  }
  if (field.type === 'TEXT') {
    rules.push(richTextMax(TEXT_MAX, t));
  }
  return rules;
}

/** A form value as the API text: dates as yyyy-MM-dd, ranges as yyyy-MM-dd/yyyy-MM-dd (TASK-062 AC1). */
function apiText(type: RequestTypeField['type'], value: FieldValue): string | undefined {
  if (value === undefined || value === null) {
    return undefined;
  }
  if (type === 'DATE') {
    return toIsoDate(value as Dayjs);
  }
  if (type === 'DATE_RANGE') {
    return toIsoRange(value as [Dayjs | null, Dayjs | null]);
  }
  const text = String(value).trim();
  return text === '' ? undefined : text;
}

function cleanValues(
  fields: readonly RequestTypeField[],
  values: FieldValues | undefined,
): Record<string, string> {
  const cleaned: Record<string, string> = {};
  for (const field of fields) {
    const text = apiText(field.type, values?.[field.id]);
    if (text !== undefined) {
      cleaned[field.id] = text;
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
          rules={fieldRules(field, t)}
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
  onFinish: (raw: { requestTypeId: string; values?: FieldValues }) => void;
  onCancel: () => void;
}): ReactElement {
  const [form] = Form.useForm<{
    requestTypeId: string;
    values: FieldValues;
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
        {selectedType?.description && (
          <div className="mb-4 text-text-muted">
            <RichTextDisplay html={selectedType.description} />
          </div>
        )}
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
    (item) => item.status === 'ACTIVE' && !SYSTEM_ONLY_TEMPLATES.has(item.templateCode ?? ''),
  );
  const selectedType = activeTypes.find((item) => item.id === selectedTypeId);

  const handleFinish = async (raw: {
    requestTypeId: string;
    values?: FieldValues;
  }): Promise<void> => {
    try {
      const created = await submit.mutateAsync({
        requestTypeId: raw.requestTypeId,
        values: cleanValues(selectedType?.fields ?? [], raw.values),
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
