import { Form, Input, Modal, Select, TreeSelect } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { buildTree, useUnits } from '../../organization';
import { useChangeAccount, useRoles, type Account, type AccountChange } from '../api/useAccess';
import { ErrorAlert } from './ErrorAlert';

interface AccountForm {
  email: string;
  roleId?: string;
  unitId?: string;
}

interface AccountDialogProps {
  /** The working company: the role is given there (TASK-057). */
  companyId: string;
  /** The account whose role changes, or undefined to create (and invite) one. */
  account?: Account;
  onClose: () => void;
}

/** The one role in the company, and its root unit for a UNIT-scoped role (US-09 AC2). */
function RoleFields({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const form = Form.useFormInstance<AccountForm>();
  const roleId = Form.useWatch('roleId', form);
  const roles = useRoles(companyId);
  const units = useUnits(companyId);
  const role = roles.data?.find((r) => r.id === roleId);
  return (
    <>
      <Form.Item
        label={t('access.accounts.role')}
        name="roleId"
        rules={[{ required: true, message: t('access.required') }]}
      >
        <Select
          loading={roles.isLoading}
          options={(roles.data ?? []).map((r) => ({ value: r.id, label: r.name }))}
          onChange={() => {
            form.setFieldValue('unitId', undefined);
          }}
        />
      </Form.Item>
      {role?.scope === 'UNIT' && (
        <Form.Item
          label={t('access.accounts.unit')}
          name="unitId"
          tooltip={t('access.accounts.unitHint')}
          rules={[{ required: true, message: t('access.accounts.unitRequired') }]}
        >
          <TreeSelect
            treeDefaultExpandAll
            fieldNames={{ value: 'key', label: 'title' }}
            treeData={buildTree(units.data ?? [])}
          />
        </Form.Item>
      )}
    </>
  );
}

/**
 * Create an account with its role in the working company (sends the activation e-mail), or change its role there
 * (US-09, TASK-057: one role per company).
 */
export function AccountDialog({ companyId, account, onClose }: AccountDialogProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const change = useChangeAccount();
  const [form] = Form.useForm<AccountForm>();
  return (
    <Modal
      open
      title={account ? t('access.accounts.editRoles') : t('access.accounts.add')}
      okText={account ? t('access.save') : t('access.accounts.invite')}
      cancelText={t('access.cancel')}
      confirmLoading={change.isPending}
      onOk={() => {
        form.submit();
      }}
      onCancel={onClose}
    >
      <ErrorAlert error={change.error} />
      <Form<AccountForm>
        form={form}
        layout="vertical"
        initialValues={{
          email: account?.email ?? '',
          roleId: account?.role?.roleId,
          unitId: account?.role?.unitId ?? undefined,
        }}
        onFinish={({ email, roleId, unitId }) => {
          const body = { roleId: roleId ?? '', unitId: unitId ?? null };
          const next: AccountChange = account
            ? { kind: 'assign', id: account.id, companyId, body }
            : { kind: 'create', companyId, body: { email: email.trim(), ...body } };
          // the toast follows the request, not this component: it still shows if the user leaves before the server answers
          void change.mutateAsync(next, { onSuccess: onClose }).then(
            () => {
              notify.success(`access.accounts.done.${next.kind}`);
            },
            () => undefined,
          );
        }}
      >
        <Form.Item
          label={t('access.accounts.email')}
          name="email"
          tooltip={t('access.accounts.emailHint')}
          rules={[
            { required: true, type: 'email', max: 254, message: t('access.accounts.emailInvalid') },
          ]}
        >
          <Input type="email" disabled={account !== undefined} />
        </Form.Item>
        <RoleFields companyId={companyId} />
      </Form>
    </Modal>
  );
}
