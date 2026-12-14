import { Alert, Form, Input, InputNumber, Modal, Select, Switch } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import {
  CUSTOM_FIELD_TYPES,
  useSaveCustomField,
  type CustomField,
  type CustomFieldRequest,
  type CustomFieldType,
} from '../api/useCustomFields';

interface Values {
  name?: string;
  type?: CustomFieldType;
  options?: string[];
  required?: boolean;
  position?: number;
}

const NEW_FIELD: Values = { type: 'TEXT', options: [], required: false, position: 0 };

function toValues(field: CustomField | undefined): Values {
  return field
    ? {
        name: field.name,
        type: field.type,
        options: field.options,
        required: field.required,
        position: field.position,
      }
    : NEW_FIELD;
}

function toRequest(
  values: Values,
  companyId: string,
  field: CustomField | undefined,
): CustomFieldRequest {
  const type = values.type ?? 'TEXT';
  return {
    companyId,
    name: values.name?.trim() ?? '',
    type,
    options: type === 'SELECT' ? (values.options ?? []).map((o) => o.trim()) : [],
    required: values.required ?? false,
    position: values.position ?? 0,
    version: field?.version ?? null,
  };
}

/** Name, type (fixed once created), options of a SELECT field, required flag and order. */
function FieldInputs({ editing }: { editing: boolean }): ReactElement {
  const { t } = useTranslation();
  const type = Form.useWatch<CustomFieldType | undefined>('type');
  const required = { required: true, message: t('employee.form.required') };
  return (
    <>
      <Form.Item
        name="name"
        label={t('employee.custom.name')}
        rules={[{ ...required, whitespace: true }, { max: 100 }]}
      >
        <Input />
      </Form.Item>
      <Form.Item
        name="type"
        label={t('employee.custom.type')}
        extra={editing ? t('employee.custom.typeLocked') : undefined}
        rules={[required]}
      >
        <Select
          disabled={editing}
          options={CUSTOM_FIELD_TYPES.map((v) => ({
            value: v,
            label: t(`employee.custom.types.${v}`),
          }))}
        />
      </Form.Item>
      {type === 'SELECT' && (
        <Form.Item
          name="options"
          label={t('employee.custom.options')}
          extra={t('employee.custom.optionsHint')}
          rules={[required]}
        >
          <Select mode="tags" open={false} />
        </Form.Item>
      )}
      <Form.Item
        name="required"
        label={t('employee.custom.required')}
        tooltip={t('employee.custom.requiredHint')}
        valuePropName="checked"
      >
        <Switch />
      </Form.Item>
      <Form.Item
        name="position"
        label={t('employee.custom.position')}
        tooltip={t('employee.custom.positionHint')}
      >
        <InputNumber min={0} max={999} precision={0} />
      </Form.Item>
    </>
  );
}

/** Adds or changes a custom field (US-03): the type is fixed once created, options can only be added. */
export function CustomFieldForm(props: {
  companyId: string;
  field?: CustomField;
  onClose: () => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<Values>();
  const save = useSaveCustomField();
  const editing = props.field !== undefined;
  const submit = (values: Values): void => {
    save.mutate(
      { id: props.field?.id, body: toRequest(values, props.companyId, props.field) },
      {
        onSuccess: () => {
          notify.success('employee.custom.saved');
          props.onClose();
        },
      },
    );
  };
  return (
    <Modal
      open
      title={t(editing ? 'employee.custom.editTitle' : 'employee.custom.addTitle')}
      okText={t('employee.form.save')}
      cancelText={t('employee.form.cancel')}
      confirmLoading={save.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={props.onClose}
      destroyOnHidden
    >
      {save.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(save.error))} />
      )}
      <Form<Values>
        form={form}
        layout="vertical"
        onFinish={submit}
        initialValues={toValues(props.field)}
      >
        <FieldInputs editing={editing} />
      </Form>
    </Modal>
  );
}
