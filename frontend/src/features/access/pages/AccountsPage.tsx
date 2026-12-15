import { Button, Space, Table, Tag, Tooltip, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import { useRef, useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { useWorkingCompany } from '../../workspace';
import { useAccounts, useChangeAccount, type Account } from '../api/useAccess';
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
  run: (request: RowRequest) => void;
  /** True while that row's unlock / resend is being sent: its button stays busy (TASK-053 AC6). */
  sending: (kind: 'unlock' | 'invite', id: string) => boolean;
  /** Asks first: the user loses access (TASK-052 AC1). */
  lock: (account: Account) => void;
  /** Asks first: takes the account's role in the working company away (TASK-057 AC4). */
  remove: (account: Account) => void;
  /** Asks first: every device of the account is signed out (TASK-023 AC5). */
  revoke: (account: Account) => void;
}

/** Unlock for a locked account (no confirm), lock (asks first) for the others. */
function lockButton(t: TFunction, account: Account, actions: AccountActions): ReactElement {
  const { id } = account;
  return account.status === 'DISABLED' ? (
    <Button
      size="small"
      loading={actions.sending('unlock', id)}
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
  );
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
      {account.role && (
        <Button
          size="small"
          danger
          onClick={() => {
            actions.remove(account);
          }}
        >
          {t('access.accounts.remove')}
        </Button>
      )}
      {lockButton(t, account, actions)}
      {account.status === 'ACTIVE' && (
        <Button
          size="small"
          onClick={() => {
            actions.revoke(account);
          }}
        >
          {t('access.accounts.revoke')}
        </Button>
      )}
      {account.status === 'PENDING' && (
        <Button
          size="small"
          loading={actions.sending('invite', id)}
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
      render: (status: Account['status'], account: Account) => (
        <Tag color={STATUS_COLORS[status]}>
          {account.disabledReason === 'LEFT'
            ? t('access.accounts.statuses.LEFT')
            : t(`access.accounts.statuses.${status}`)}
        </Tag>
      ),
    },
    {
      title: t('access.accounts.role'),
      key: 'role',
      render: (_: unknown, account: Account) =>
        account.role?.roleName ?? (
          <span className="text-text-muted">{t('access.accounts.noRole')}</span>
        ),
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

interface RowRequest {
  kind: 'unlock' | 'invite';
  id: string;
}

/**
 * Unlock / resend from a row (TASK-052 AC4: no confirm). Each row request is tracked on its own, so its button stays busy
 * and a second click is ignored until the server answers, while other rows stay usable (TASK-053 AC6).
 */
function useRowRequests(change: ReturnType<typeof useChangeAccount>): {
  run: (request: RowRequest) => void;
  sending: (kind: RowRequest['kind'], id: string) => boolean;
} {
  const notify = useNotify();
  // the ref blocks a second click before React re-renders; the state drives the busy buttons
  const open = useRef(new Set<string>());
  const [busy, setBusy] = useState<ReadonlySet<string>>(new Set());
  const keyOf = (kind: RowRequest['kind'], id: string): string => `${kind}:${id}`;
  const settle = (key: string): void => {
    open.current.delete(key);
    setBusy(new Set(open.current));
  };
  return {
    run: (request) => {
      const key = keyOf(request.kind, request.id);
      if (open.current.has(key)) {
        return;
      }
      open.current.add(key);
      setBusy(new Set(open.current));
      // the toast follows the request, not this component: it still shows if the user leaves before the server answers
      void change.mutateAsync(request).then(
        () => {
          settle(key);
          notify.success(`access.accounts.done.${request.kind}`);
        },
        () => {
          settle(key);
        },
      );
    },
    sending: (kind, id) => busy.has(keyOf(kind, id)),
  };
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

/** Signs the account out everywhere after the user confirms (TASK-023 AC5); they may log in again. */
function useRevokeSessions(
  change: ReturnType<typeof useChangeAccount>,
): (account: Account) => void {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  return (account) => {
    confirm({
      title: t('access.accounts.revokeConfirm', { email: account.email }),
      description: t('access.accounts.revokeDescription'),
      confirmText: t('access.accounts.revoke'),
      onConfirm: async () => {
        await change.mutateAsync({ kind: 'revoke', id: account.id });
        notify.success('access.accounts.done.revoke', { email: account.email });
      },
    });
  };
}

/** Takes the account out of the working company after the user confirms (TASK-057 AC4). */
function useRemoveAccount(
  change: ReturnType<typeof useChangeAccount>,
  companyId: string | undefined,
): (account: Account) => void {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  return (account) => {
    if (!companyId) {
      return;
    }
    confirm({
      title: t('access.accounts.removeConfirm', { email: account.email }),
      description: t('access.accounts.removeDescription'),
      confirmText: t('access.accounts.remove'),
      onConfirm: async () => {
        await change.mutateAsync({ kind: 'remove', id: account.id, companyId });
        notify.success('access.accounts.done.remove', { email: account.email });
      },
    });
  };
}

/**
 * Accounts of the working company (US-09, TASK-057): invite with a role, change or remove the role there,
 * lock / unlock, sign out everywhere, resend the activation e-mail.
 */
export function AccountsPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const accounts = useAccounts(companyId);
  const change = useChangeAccount();
  const [editing, setEditing] = useState<{ account?: Account } | null>(null);
  const [prevCompanyId, setPrevCompanyId] = useState(companyId);
  if (prevCompanyId !== companyId) {
    setPrevCompanyId(companyId);
    setEditing(null);
  }
  const lock = useLockAccount(change);
  const remove = useRemoveAccount(change, companyId);
  const revoke = useRevokeSessions(change);
  const { run, sending } = useRowRequests(change);
  const actions: AccountActions = {
    edit: (account) => {
      setEditing({ account });
    },
    run,
    sending,
    lock,
    remove,
    revoke,
  };
  return (
    <section>
      <div className="mb-4 flex items-center justify-between">
        <h1 className="text-xl font-semibold">{t('access.accounts.title')}</h1>
        <Button
          type="primary"
          disabled={!companyId}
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
      {editing && companyId && (
        <AccountDialog
          companyId={companyId}
          account={editing.account}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
    </section>
  );
}
