import { DeleteOutlined, PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Form, Input, InputNumber, Modal, Select, Switch } from 'antd';
import type { FormInstance } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { errorKey } from '../api/errors';
import {
  useSaveTemplate,
  type AssigneeKind,
  type AssigneeOptions,
  type ChecklistKind,
  type TemplateRequest,
  type TemplateResponse,
} from '../api/useOnboarding';

interface ItemDraft {
  id?: string | null;
  title: string;
  description?: string | null;
  assigneeKind: AssigneeKind;
  assigneeTarget?: string;
  dueOffsetDays: number;
}

interface FormValues {
  name: string;
  description?: string;
  active: boolean;
  isDefault: boolean;
  assetReturnRoleId?: string;
  items: ItemDraft[];
}

interface Props {
  companyId: string;
  kind: ChecklistKind;
  editing?: TemplateResponse;
  assignees?: AssigneeOptions;
  onClose: () => void;
}

function buildInitialValues(editing?: TemplateResponse): FormValues {
  if (!editing) {
    return {
      name: '',
      description: '',
      active: true,
      isDefault: true,
      items: [{ title: '', assigneeKind: 'ROLE', dueOffsetDays: 0 }],
    };
  }
  return {
    name: editing.name,
    description: editing.description ?? '',
    active: editing.active,
    isDefault: editing.isDefault,
    assetReturnRoleId: editing.assetReturnRoleId ?? undefined,
    items: editing.items.map((item) => ({
      id: item.id,
      title: item.title,
      description: item.description ?? '',
      assigneeKind: item.assigneeKind,
      assigneeTarget:
        item.assigneeKind === 'ROLE'
          ? (item.assigneeRoleId ?? undefined)
          : (item.assigneeEmployeeId ?? undefined),
      dueOffsetDays: item.dueOffsetDays,
    })),
  };
}

function toTemplateRequest(
  kind: ChecklistKind,
  values: FormValues,
  version?: number,
): TemplateRequest {
  return {
    kind,
    name: values.name.trim(),
    description: values.description?.trim() ? values.description.trim() : null,
    active: values.active,
    isDefault: values.isDefault,
    assetReturnRoleId: kind === 'OFFBOARDING' ? (values.assetReturnRoleId ?? null) : null,
    version: version ?? null,
    items: values.items.map((item) => ({
      id: item.id ?? null,
      title: item.title.trim(),
      description: item.description?.trim() ? item.description.trim() : null,
      assigneeKind: item.assigneeKind,
      assigneeRoleId: item.assigneeKind === 'ROLE' ? (item.assigneeTarget ?? null) : null,
      assigneeEmployeeId: item.assigneeKind === 'EMPLOYEE' ? (item.assigneeTarget ?? null) : null,
      dueOffsetDays: item.dueOffsetDays,
    })),
  };
}

interface RowProps {
  fieldKey: number;
  fieldName: number;
  canRemove: boolean;
  rowKind: AssigneeKind;
  form: FormInstance<FormValues>;
  roleOptions: { value: string; label: string }[];
  empOptions: { value: string; label: string }[];
  onRemove: () => void;
}

function TemplateAssigneeFields({
  fieldName,
  rowKind,
  form,
  roleOptions,
  empOptions,
}: {
  fieldName: number;
  rowKind: AssigneeKind;
  form: FormInstance<FormValues>;
  roleOptions: { value: string; label: string }[];
  empOptions: { value: string; label: string }[];
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name={[fieldName, 'assigneeKind']}
        label={t('onboarding.templates.assigneeKind')}
        className="mb-0 md:col-span-2"
      >
        <Select
          options={[
            { value: 'ROLE', label: t('onboarding.assigneeKinds.ROLE') },
            { value: 'EMPLOYEE', label: t('onboarding.assigneeKinds.EMPLOYEE') },
          ]}
          onChange={() => {
            form.setFieldValue(['items', fieldName, 'assigneeTarget'], undefined);
          }}
        />
      </Form.Item>
      <Form.Item
        name={[fieldName, 'assigneeTarget']}
        label={t('onboarding.templates.assigneeTarget')}
        className="mb-0 md:col-span-3"
        rules={[{ required: true, message: t('onboarding.templates.assigneeRequired') }]}
      >
        <Select
          showSearch={{ optionFilterProp: 'label' }}
          options={rowKind === 'ROLE' ? roleOptions : empOptions}
        />
      </Form.Item>
    </>
  );
}

function TemplateItemRow({
  fieldName,
  canRemove,
  rowKind,
  form,
  roleOptions,
  empOptions,
  onRemove,
}: RowProps): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="rounded border border-border p-3">
      <div className="grid grid-cols-1 gap-3 md:grid-cols-12">
        <Form.Item
          name={[fieldName, 'title']}
          label={t('onboarding.templates.itemTitle')}
          className="mb-0 md:col-span-5"
          rules={[
            { required: true, whitespace: true, message: t('onboarding.templates.titleRequired') },
          ]}
        >
          <Input maxLength={200} />
        </Form.Item>
        <TemplateAssigneeFields
          fieldName={fieldName}
          rowKind={rowKind}
          form={form}
          roleOptions={roleOptions}
          empOptions={empOptions}
        />
        <Form.Item
          name={[fieldName, 'dueOffsetDays']}
          label={t('onboarding.templates.dueOffset')}
          className="mb-0 md:col-span-2"
        >
          <InputNumber min={-365} max={365} className="w-full" />
        </Form.Item>
      </div>
      {canRemove && (
        <div className="mt-2 text-right">
          <Button size="small" danger icon={<DeleteOutlined />} onClick={onRemove}>
            {t('common.delete')}
          </Button>
        </div>
      )}
    </div>
  );
}

function TemplateItemsList({
  form,
  roleOptions,
  empOptions,
}: {
  form: FormInstance<FormValues>;
  roleOptions: { value: string; label: string }[];
  empOptions: { value: string; label: string }[];
}): ReactElement {
  const { t } = useTranslation();
  const watchedItems = Form.useWatch('items', form);
  const items = (watchedItems as (ItemDraft | undefined)[] | undefined) ?? [];
  return (
    <Form.List name="items">
      {(fields, { add, remove }) => (
        <div className="space-y-3">
          {fields.map((field, index) => (
            <TemplateItemRow
              key={field.key}
              fieldKey={field.key}
              fieldName={field.name}
              canRemove={fields.length > 1}
              rowKind={items[index]?.assigneeKind ?? 'ROLE'}
              form={form}
              roleOptions={roleOptions}
              empOptions={empOptions}
              onRemove={() => {
                remove(field.name);
              }}
            />
          ))}
          <Button
            type="dashed"
            icon={<PlusOutlined />}
            onClick={() => {
              add({ title: '', assigneeKind: 'ROLE', dueOffsetDays: 0 });
            }}
          >
            {t('onboarding.templates.addItem')}
          </Button>
        </div>
      )}
    </Form.List>
  );
}

function TemplateHeaderFields({
  kind,
  roleOptions,
}: {
  kind: ChecklistKind;
  roleOptions: { value: string; label: string }[];
}): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="name"
        label={t('onboarding.templates.name')}
        rules={[
          { required: true, whitespace: true, message: t('onboarding.templates.nameRequired') },
        ]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <div className="flex flex-wrap gap-6">
        <Form.Item
          name="isDefault"
          label={t('onboarding.templates.isDefault')}
          valuePropName="checked"
        >
          <Switch />
        </Form.Item>
        <Form.Item name="active" label={t('onboarding.templates.active')} valuePropName="checked">
          <Switch />
        </Form.Item>
        {kind === 'OFFBOARDING' && (
          <Form.Item
            name="assetReturnRoleId"
            label={t('onboarding.templates.assetReturnRole')}
            className="min-w-56 flex-1"
          >
            <Select allowClear options={roleOptions} />
          </Form.Item>
        )}
      </div>
    </>
  );
}

export function TemplateFormModal({
  companyId,
  kind,
  editing,
  assignees,
  onClose,
}: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const save = useSaveTemplate(companyId);
  const [form] = Form.useForm<FormValues>();
  const roleOptions = (assignees?.roles ?? []).map((r) => ({ value: r.id, label: r.name }));
  const empOptions = (assignees?.employees ?? []).map((e) => ({
    value: e.id,
    label: `${e.code} — ${e.fullName}`,
  }));

  return (
    <Modal
      open
      width={720}
      title={editing ? t('onboarding.templates.edit') : t('onboarding.templates.add')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={save.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
      destroyOnHidden
    >
      {save.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(save.error))} />
      )}
      <Form<FormValues>
        form={form}
        layout="vertical"
        initialValues={buildInitialValues(editing)}
        onFinish={(values) => {
          save.mutate(
            { id: editing?.id, body: toTemplateRequest(kind, values, editing?.version) },
            {
              onSuccess: () => {
                notify.success('onboarding.templates.saved');
                onClose();
              },
            },
          );
        }}
      >
        <TemplateHeaderFields kind={kind} roleOptions={roleOptions} />
        <div className="mb-2 font-medium">{t('onboarding.templates.itemsTitle')}</div>
        <TemplateItemsList form={form} roleOptions={roleOptions} empOptions={empOptions} />
      </Form>
    </Modal>
  );
}
