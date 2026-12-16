import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Empty, Skeleton, Table, Tabs, Tag } from 'antd';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import {
  useOnboardingAssignees,
  useOnboardingTemplates,
  type ChecklistKind,
  type TemplateResponse,
} from '../api/useOnboarding';
import { TemplateFormModal } from '../components/TemplateFormModal';

interface TableProps {
  rows: TemplateResponse[];
  canUpdate: boolean;
  onEdit: (row: TemplateResponse) => void;
}

function TemplatesTable({ rows, canUpdate, onEdit }: TableProps): ReactElement {
  const { t } = useTranslation();
  if (rows.length === 0) {
    return <Empty description={t('onboarding.templates.empty')} />;
  }
  return (
    <Table<TemplateResponse>
      rowKey="id"
      pagination={false}
      dataSource={rows}
      columns={[
        { title: t('onboarding.templates.name'), dataIndex: 'name' },
        {
          title: t('onboarding.templates.itemsTitle'),
          render: (_v, row) => t('onboarding.templates.itemCount', { count: row.items.length }),
        },
        {
          title: t('onboarding.checklists.status'),
          render: (_v, row) => (
            <div className="flex gap-1">
              {row.isDefault && <Tag color="blue">{t('onboarding.templates.isDefault')}</Tag>}
              <Tag color={row.active ? 'green' : 'default'}>
                {row.active ? t('onboarding.templates.active') : t('onboarding.templates.inactive')}
              </Tag>
            </div>
          ),
        },
        {
          title: '',
          align: 'right',
          render: (_v, row) =>
            canUpdate && (
              <Button
                size="small"
                icon={<EditOutlined />}
                onClick={() => {
                  onEdit(row);
                }}
              >
                {t('access.edit')}
              </Button>
            ),
        },
      ]}
    />
  );
}

export function ChecklistTemplatesPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId, isPending: companyPending } = useWorkingCompany();
  const [kind, setKind] = useState<ChecklistKind>('ONBOARDING');
  const [editing, setEditing] = useState<TemplateResponse | null | undefined>(undefined);
  const templates = useOnboardingTemplates(companyId, kind);
  const assignees = useOnboardingAssignees(companyId);

  if (companyPending || templates.isPending) return <Skeleton active />;
  if (!companyId) return <Empty />;

  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-xl font-semibold">{t('onboarding.templates.title')}</h1>
        {can(me.data, companyId, 'ONBOARDING:CREATE') && (
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null);
            }}
          >
            {t('onboarding.templates.add')}
          </Button>
        )}
      </div>
      <Tabs
        activeKey={kind}
        onChange={(next) => {
          setKind(next as ChecklistKind);
        }}
        items={[
          { key: 'ONBOARDING', label: t('onboarding.kinds.ONBOARDING') },
          { key: 'OFFBOARDING', label: t('onboarding.kinds.OFFBOARDING') },
        ]}
      />
      {templates.error && (
        <Alert className="mb-4" type="error" showIcon title={t(errorKey(templates.error))} />
      )}
      <TemplatesTable
        rows={templates.data ?? []}
        canUpdate={can(me.data, companyId, 'ONBOARDING:UPDATE')}
        onEdit={(row) => {
          setEditing(row);
        }}
      />
      {editing !== undefined && (
        <TemplateFormModal
          companyId={companyId}
          kind={kind}
          editing={editing ?? undefined}
          assignees={assignees.data}
          onClose={() => {
            setEditing(undefined);
          }}
        />
      )}
    </section>
  );
}
