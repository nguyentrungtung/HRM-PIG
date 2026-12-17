import { Form, Input, InputNumber, Modal, Select, Switch } from 'antd';
import type { FormInstance } from 'antd';
import { useEffect, useRef, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useCreateRegister,
  useUpdateRegister,
  type CorrespondenceRegisterResponse,
  type LetterDirection,
} from '../api/useCorrespondence';
import { ErrorAlert } from './ErrorAlert';

interface RegisterFormValues {
  direction: LetterDirection;
  name: string;
  code?: string;
  year: number;
  active: boolean;
  isDefault: boolean;
}

interface Props {
  open: boolean;
  companyId: string;
  editing: CorrespondenceRegisterResponse | null;
  onClose: () => void;
}

function initialValues(editing: CorrespondenceRegisterResponse | null): RegisterFormValues {
  return editing
    ? {
        direction: editing.direction,
        name: editing.name,
        code: editing.code ?? '',
        year: editing.year,
        active: editing.active,
        isDefault: editing.isDefault,
      }
    : {
        direction: 'INCOMING',
        name: '',
        code: '',
        year: new Date().getFullYear(),
        active: true,
        isDefault: false,
      };
}

function RegisterFormFields({ isEditing }: { isEditing: boolean }): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        name="direction"
        label={t('correspondence.registers.direction')}
        rules={[{ required: true, message: t('correspondence.registers.directionRequired') }]}
      >
        <Select
          disabled={isEditing}
          options={[
            { value: 'INCOMING', label: t('correspondence.directions.INCOMING') },
            { value: 'OUTGOING', label: t('correspondence.directions.OUTGOING') },
          ]}
        />
      </Form.Item>
      <Form.Item
        name="name"
        label={t('correspondence.registers.name')}
        rules={[
          { required: true, whitespace: true, message: t('correspondence.registers.nameRequired') },
        ]}
      >
        <Input maxLength={100} />
      </Form.Item>
      <Form.Item name="code" label={t('correspondence.registers.code')}>
        <Input maxLength={30} placeholder="CVD" />
      </Form.Item>
      <Form.Item
        name="year"
        label={t('correspondence.registers.year')}
        rules={[{ required: true, message: t('correspondence.registers.yearRequired') }]}
      >
        <InputNumber className="w-full" min={2000} max={2100} disabled={isEditing} />
      </Form.Item>
      {isEditing ? (
        <Form.Item
          name="active"
          label={t('correspondence.registers.active')}
          valuePropName="checked"
        >
          <Switch />
        </Form.Item>
      ) : null}
      <Form.Item
        name="isDefault"
        label={t('correspondence.registers.isDefault')}
        valuePropName="checked"
      >
        <Switch />
      </Form.Item>
    </>
  );
}

async function submitRegister(
  form: FormInstance<RegisterFormValues>,
  editing: CorrespondenceRegisterResponse | null,
  create: ReturnType<typeof useCreateRegister>,
  update: ReturnType<typeof useUpdateRegister>,
): Promise<string | null> {
  const values = await form.validateFields().catch(() => undefined);
  if (!values) return null;
  const code = values.code?.trim() ? values.code.trim() : null;
  if (editing) {
    const updated = await update.mutateAsync({
      id: editing.id,
      body: {
        name: values.name.trim(),
        code,
        active: values.active,
        isDefault: values.isDefault,
        version: editing.version,
      },
    });
    return `updated:${updated.name}`;
  }
  const created = await create.mutateAsync({
    direction: values.direction,
    name: values.name.trim(),
    code,
    year: values.year,
    isDefault: values.isDefault,
  });
  return `created:${created.name}`;
}

export function RegisterFormModal({ open, companyId, editing, onClose }: Props): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [form] = Form.useForm<RegisterFormValues>();
  const create = useCreateRegister(companyId);
  const update = useUpdateRegister();
  const submittingRef = useRef(false);
  const mutation = editing ? update : create;

  useEffect(() => {
    if (!open) return;
    create.reset();
    update.reset();
    form.setFieldsValue(initialValues(editing));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, editing]);

  const handleOk = async (): Promise<void> => {
    if (submittingRef.current) return;
    submittingRef.current = true;
    try {
      const outcome = await submitRegister(form, editing, create, update);
      if (!outcome) return;
      const [kind, name] = outcome.split(':');
      notify.success(
        t(
          kind === 'updated'
            ? 'correspondence.registers.done.updated'
            : 'correspondence.registers.done.created',
          { name },
        ),
      );
      onClose();
    } catch {
      // ErrorAlert renders mutation.error
    } finally {
      submittingRef.current = false;
    }
  };

  return (
    <Modal
      open={open}
      title={editing ? t('correspondence.registers.edit') : t('correspondence.registers.add')}
      okText={t('common.save')}
      cancelText={t('common.cancel')}
      confirmLoading={mutation.isPending}
      onOk={() => void handleOk()}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={mutation.error} />
      <Form form={form} layout="vertical">
        <RegisterFormFields isEditing={Boolean(editing)} />
      </Form>
    </Modal>
  );
}
