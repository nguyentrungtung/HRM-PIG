import { Button, Select, Space, Table, Tag, type TableColumnsType } from 'antd';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { useCompanies } from '../../organization';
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
            onClick={() => {
              actions.edit({ mode: 'copy', role });
            }}
          >
            {t('access.roles.copyAction')}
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

interface ToolbarProps {
  companyId?: string;
  onChange: (id: string) => void;
  onAdd: () => void;
}

/** Company whose roles are shown, and the button adding a role to it. */
function Toolbar({ companyId, onChange, onAdd }: ToolbarProps): ReactElement {
  const { t } = useTranslation();
  const companies = useCompanies();
  return (
    <Space wrap>
      <Select
        aria-label={t('access.company')}
        className="min-w-48"
        value={companyId}
        loading={companies.isLoading}
        options={(companies.data ?? []).map((c) => ({ value: c.id, label: c.name }))}
        onChange={onChange}
      />
      <Button type="primary" disabled={!companyId} onClick={onAdd}>
        {t('access.roles.add')}
      </Button>
    </Space>
  );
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

/** Roles of a company (US-08): list, create, edit, copy, delete unused ones. */
export function RolesPage(): ReactElement {
  const { t } = useTranslation();
  const companies = useCompanies();
  const [chosen, setChosen] = useState<string>();
  const companyId = chosen ?? companies.data?.[0]?.id;
  const roles = useRoles(companyId);
  const change = useChangeRole(companyId ?? '');
  const [editing, setEditing] = useState<RoleEditing | null>(null);
  const [conflict, setConflict] = useState<Error | null>(null);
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
        <Toolbar
          companyId={companyId}
          onChange={setChosen}
          onAdd={() => {
            actions.edit({ mode: 'create' });
          }}
        />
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
