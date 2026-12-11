import { Button, Form, Input, Modal } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import {
  useChangeAccount,
  type Account,
  type AccountChange,
  type AssignmentRequest,
} from '../api/useAccess';
import { AssignmentRow, type AssignmentForm } from './AssignmentRow';
import { ErrorAlert } from './ErrorAlert';

interface AccountForm {
  email: string;
  assignments: AssignmentForm[];
}

interface AccountDialogProps {
  /** The account whose roles change, or undefined to create (and invite) one. */
  account?: Account;
  onClose: () => void;
}

function toRequest(rows: AssignmentForm[]): AssignmentRequest[] {
  return rows.map((row) => ({ roleId: row.roleId ?? '', unitId: row.unitId ?? null }));
}

function initialValues(account: Account | undefined): AccountForm {
  return {
    email: account?.email ?? '',
    assignments: account
      ? account.assignments.map((a) => ({
          companyId: a.companyId,
          roleId: a.roleId,
          unitId: a.unitId ?? undefined,
        }))
      : [{}],
  };
}

/** The roles being given: one row per role. */
function AssignmentList(): ReactElement {
  const { t } = useTranslation();
  return (
    <Form.List name="assignments">
      {(fields, { add, remove }) => (
        <>
          <div className="mb-2 font-medium">{t('access.accounts.roles')}</div>
          {fields.map((field) => (
            <AssignmentRow
              key={field.key}
              name={field.name}
              onRemove={() => {
                remove(field.name);
              }}
            />
          ))}
          <Button
            onClick={() => {
              add({});
            }}
          >
            {t('access.accounts.addRole')}
          </Button>
        </>
      )}
    </Form.List>
  );
}

/** Create an account with its roles (sends the activation e-mail), or change the roles (US-09). */
export function AccountDialog({ account, onClose }: AccountDialogProps): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const change = useChangeAccount();
  const [form] = Form.useForm<AccountForm>();
  return (
    <Modal
      open
      width={720}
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
        initialValues={initialValues(account)}
        onFinish={({ email, assignments }) => {
          const rows = toRequest(assignments);
          const next: AccountChange = account
            ? { kind: 'assign', id: account.id, assignments: rows }
            : { kind: 'create', body: { email: email.trim(), assignments: rows } };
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
          rules={[
            { required: true, type: 'email', max: 254, message: t('access.accounts.emailInvalid') },
          ]}
        >
          <Input type="email" disabled={account !== undefined} />
        </Form.Item>
        <AssignmentList />
      </Form>
    </Modal>
  );
}
