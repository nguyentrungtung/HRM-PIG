import { Form, Input, Modal, Select, Switch } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { isConflict } from '../api/errors';
import {
  SCOPES,
  useChangeRole,
  type Feature,
  type PermissionAction,
  type Role,
  type RoleScope,
} from '../api/useAccess';
import { ErrorAlert } from './ErrorAlert';
import { PermissionMatrix } from './PermissionMatrix';

interface RoleForm {
  name: string;
  scope: RoleScope;
  viewSensitive: boolean;
  permissions: string[];
  version?: number;
}

export type RoleEditing =
  { mode: 'create' } | { mode: 'edit'; role: Role } | { mode: 'copy'; role: Role };

interface RoleDialogProps {
  companyId: string;
  editing: RoleEditing;
  onClose: () => void;
  /** Called (instead of keeping the dialog open) when someone else saved the role first. */
  onConflict: (error: Error) => void;
}

function initialValues(editing: RoleEditing, copyName: (name: string) => string): RoleForm {
  if (editing.mode === 'create') {
    return { name: '', scope: 'SELF', viewSensitive: false, permissions: [] };
  }
  const { role } = editing;
  return {
    name: editing.mode === 'copy' ? copyName(role.name) : role.name,
    scope: role.scope,
    viewSensitive: role.viewSensitive,
    permissions: role.permissions.map((p) => `${p.feature}:${p.action}`),
    version: editing.mode === 'edit' ? role.version : undefined,
  };
}

function toPermission(authority: string): { feature: Feature; action: PermissionAction } {
  const [feature, action] = authority.split(':');
  return { feature: feature as Feature, action: action as PermissionAction };
}

/** Name, scope, sensitive flag and permission matrix of a role. */
function RoleFields(): ReactElement {
  const { t } = useTranslation();
  return (
    <>
      <Form.Item
        label={t('access.roles.name')}
        name="name"
        rules={[{ required: true, whitespace: true, max: 100, message: t('access.required') }]}
      >
        <Input />
      </Form.Item>
      <Form.Item label={t('access.roles.scope')} name="scope" rules={[{ required: true }]}>
        <Select options={SCOPES.map((s) => ({ value: s, label: t(`access.scopes.${s}`) }))} />
      </Form.Item>
      <Form.Item label={t('access.roles.sensitive')} name="viewSensitive" valuePropName="checked">
        <Switch />
      </Form.Item>
      <Form.Item label={t('access.roles.permissions')} name="permissions">
        <PermissionMatrix />
      </Form.Item>
    </>
  );
}

/** Success toast of each dialog mode (key under access.roles.done). */
const DONE = { create: 'create', edit: 'update', copy: 'copy' } as const;

/** Create, edit or copy ("Nhân bản", US-08 AC4) a role: name, scope, sensitive flag, matrix. */
export function RoleDialog({
  companyId,
  editing,
  onClose,
  onConflict,
}: RoleDialogProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const change = useChangeRole(companyId);
  const [form] = Form.useForm<RoleForm>();
  return (
    <Modal
      open
      width={720}
      title={t(`access.roles.${editing.mode}`)}
      okText={t('access.save')}
      cancelText={t('access.cancel')}
      confirmLoading={change.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={change.error} />
      <Form<RoleForm>
        form={form}
        layout="vertical"
        initialValues={initialValues(editing, (name) => t('access.roles.copyName', { name }))}
        onFinish={({ permissions, ...rest }) => {
          const body = { ...rest, permissions: permissions.map(toPermission) };
          // the toast follows the request, not this component: it still shows if the user leaves before the server answers
          void change
            .mutateAsync(
              editing.mode === 'edit'
                ? { kind: 'update', id: editing.role.id, body }
                : { kind: 'create', body },
              {
                onSuccess: onClose,
                onError: (error) => {
                  if (isConflict(error)) {
                    onConflict(error);
                  }
                },
              },
            )
            .then(
              () => {
                notify.success(`access.roles.done.${DONE[editing.mode]}`, { name: body.name });
              },
              () => undefined,
            );
        }}
      >
        <RoleFields />
        <Form.Item name="version" hidden>
          <Input />
        </Form.Item>
      </Form>
    </Modal>
  );
}
