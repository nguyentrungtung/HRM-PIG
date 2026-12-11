import { Button, Space, Table, Tag, Tooltip, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { useAccounts, useChangeAccount, type Account, type AccountChange } from '../api/useAccess';
import { AccountDialog } from '../components/AccountDialog';
import { ErrorAlert } from '../components/ErrorAlert';

const STATUS_COLORS: Record<Account['status'], string> = {
  PENDING: 'gold',
  ACTIVE: 'green',
  DISABLED: 'red',
};

interface AccountActions {
  edit: (account: Account) => void;
  /** Unlock and resend run at once; they are not destructive (TASK-052 AC4). */
  run: (change: AccountChange) => void;
  /** Asks first: the user loses access (TASK-052 AC1). */
  lock: (account: Account) => void;
}

function rowActions(t: TFunction, account: Account, actions: AccountActions): ReactElement {
  const { id } = account;
  return (
    <Space wrap>
      <Button
        size="small"
        onClick={() => {
          actions.edit(account);
        }}
      >
        {t('access.accounts.editRoles')}
      </Button>
      {account.status === 'DISABLED' ? (
        <Button
          size="small"
          onClick={() => {
            actions.run({ kind: 'unlock', id });
          }}
        >
          {t('access.accounts.unlock')}
        </Button>
      ) : (
        <Button
          size="small"
          danger
          onClick={() => {
            actions.lock(account);
          }}
        >
          {t('access.accounts.lock')}
        </Button>
      )}
      {account.status === 'PENDING' && (
        <Button
          size="small"
          onClick={() => {
            actions.run({ kind: 'invite', id });
          }}
        >
          {t('access.accounts.resend')}
        </Button>
      )}
    </Space>
  );
}

function columns(t: TFunction, actions: AccountActions): TableColumnsType<Account> {
  return [
    { title: t('access.accounts.email'), dataIndex: 'email' },
    {
      title: t('access.accounts.status'),
      dataIndex: 'status',
      render: (status: Account['status']) => (
        <Tag color={STATUS_COLORS[status]}>{t(`access.accounts.statuses.${status}`)}</Tag>
      ),
    },
    {
      title: t('access.accounts.roles'),
      key: 'roles',
      render: (_: unknown, account: Account) =>
        account.assignments.map((a) => a.roleName).join(', '),
    },
    {
      title: t('access.actions.title'),
      key: 'actions',
      render: (_: unknown, account: Account) =>
        account.systemAdmin ? (
          <Tooltip title={t('access.accounts.systemAdminNoActions')}>
            <span className="text-text-muted" tabIndex={0}>
              —
            </span>
          </Tooltip>
        ) : (
          rowActions(t, account, actions)
        ),
    },
  ];
}

/** Locks an account after the user confirms: they can no longer sign in (TASK-052 AC1). */
function useLockAccount(change: ReturnType<typeof useChangeAccount>): (account: Account) => void {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  return (account) => {
    confirm({
      title: t('access.accounts.lockConfirm', { email: account.email }),
      description: t('access.accounts.lockDescription'),
      confirmText: t('access.accounts.lock'),
      onConfirm: async () => {
        await change.mutateAsync({ kind: 'lock', id: account.id });
        notify.success('access.accounts.done.lock', { email: account.email });
      },
    });
  };
}

/** Accounts (US-09): invite with roles, change roles, lock / unlock, resend the activation e-mail. */
export function AccountsPage(): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const accounts = useAccounts();
  const change = useChangeAccount();
  const [editing, setEditing] = useState<{ account?: Account } | null>(null);
  const lock = useLockAccount(change);
  const actions: AccountActions = {
    edit: (account) => {
      setEditing({ account });
    },
    run: (next) => {
      // the toast follows the request, not this component: it still shows if the user leaves before the server answers
      void change.mutateAsync(next).then(
        () => {
          notify.success(`access.accounts.done.${next.kind}`);
        },
        () => undefined,
      );
    },
    lock,
  };
  return (
    <section>
      <div className="mb-4 flex items-center justify-between">
        <h1 className="text-xl font-semibold">{t('access.accounts.title')}</h1>
        <Button
          type="primary"
          onClick={() => {
            setEditing({});
          }}
        >
          {t('access.accounts.add')}
        </Button>
      </div>
      <ErrorAlert error={change.error} />
      <Table<Account>
        rowKey="id"
        loading={accounts.isLoading}
        dataSource={accounts.data ?? []}
        pagination={false}
        columns={columns(t, actions)}
      />
      {editing && (
        <AccountDialog
          account={editing.account}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
    </section>
  );
}
