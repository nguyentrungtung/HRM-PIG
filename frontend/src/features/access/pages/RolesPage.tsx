import { Button, Space, Table, Tag, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { useWorkingCompany } from '../../workspace';
import { useChangeRole, useRoles, type Role } from '../api/useAccess';
import { ErrorAlert } from '../components/ErrorAlert';
import { RoleDialog, type RoleEditing } from '../components/RoleDialog';

interface RoleActions {
  edit: (editing: RoleEditing) => void;
  remove: (role: Role) => void;
}

function columns(t: TFunction, actions: RoleActions): TableColumnsType<Role> {
  return [
    { title: t('access.roles.name'), dataIndex: 'name' },
    {
      title: t('access.roles.scope'),
      dataIndex: 'scope',
      render: (scope: Role['scope']) => t(`access.scopes.${scope}`),
    },
    {
      title: t('access.roles.sensitive'),
      dataIndex: 'viewSensitive',
      render: (sensitive: boolean) => (sensitive ? <Tag>{t('access.roles.yes')}</Tag> : null),
    },
    {
      title: t('access.actions.title'),
      key: 'actions',
      render: (_: unknown, role: Role) => (
        <Space>
          <Button
            size="small"
            onClick={() => {
              actions.edit({ mode: 'edit', role });
            }}
          >
            {t('access.edit')}
          </Button>
          <Button
            size="small"
            danger
            onClick={() => {
              actions.remove(role);
            }}
          >
            {t('access.delete')}
          </Button>
        </Space>
      ),
    },
  ];
}

/** Deletes a role after the user confirms; toast on success, the page shows a refusal (role in use). */
function useRemoveRole(
  change: ReturnType<typeof useChangeRole>,
  onStart: () => void,
): (role: Role) => void {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  return (role) => {
    confirm({
      title: t('access.roles.deleteConfirm', { name: role.name }),
      description: t('access.roles.deleteDescription'),
      confirmText: t('access.delete'),
      onConfirm: async () => {
        onStart();
        await change.mutateAsync({ kind: 'delete', id: role.id });
        notify.success('access.roles.done.delete', { name: role.name });
      },
    });
  };
}

function useRoleDialogState(companyId?: string): {
  editing: RoleEditing | null;
  setEditing: (next: RoleEditing | null) => void;
  conflict: Error | null;
  setConflict: (next: Error | null) => void;
} {
  const [editing, setEditing] = useState<RoleEditing | null>(null);
  const [conflict, setConflict] = useState<Error | null>(null);
  const [prevCompanyId, setPrevCompanyId] = useState(companyId);
  if (prevCompanyId !== companyId) {
    setPrevCompanyId(companyId);
    setEditing(null);
    setConflict(null);
  }
  return { editing, setEditing, conflict, setConflict };
}

/** Roles of the working company (US-08, TASK-057): list, create, edit, delete unused ones. */
export function RolesPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId } = useWorkingCompany();
  const roles = useRoles(companyId);
  const change = useChangeRole(companyId ?? '');
  const { editing, setEditing, conflict, setConflict } = useRoleDialogState(companyId);
  const remove = useRemoveRole(change, () => {
    setConflict(null);
  });
  const actions: RoleActions = {
    edit: (next) => {
      setConflict(null);
      change.reset();
      setEditing(next);
    },
    remove,
  };
  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-xl font-semibold">{t('access.roles.title')}</h1>
        <Button
          type="primary"
          disabled={!companyId}
          onClick={() => {
            actions.edit({ mode: 'create' });
          }}
        >
          {t('access.roles.add')}
        </Button>
      </div>
      <ErrorAlert error={conflict ?? change.error} />
      <Table<Role>
        rowKey="id"
        loading={roles.isLoading}
        dataSource={roles.data ?? []}
        pagination={false}
        columns={columns(t, actions)}
      />
      {editing && companyId && (
        <RoleDialog
          companyId={companyId}
          editing={editing}
          onClose={() => {
            setEditing(null);
          }}
          onConflict={(error) => {
            setEditing(null);
            setConflict(error);
          }}
        />
      )}
    </section>
  );
}
