import { Alert, Empty, Skeleton, Table, Tabs, Tag } from 'antd';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import {
  useChecklist,
  useChecklists,
  useMyChecklistItems,
  type AssignedItem,
  type ChecklistSummary,
} from '../api/useOnboarding';
import { ChecklistPanel } from '../components/ChecklistPanel';

function MineTab({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const mine = useMyChecklistItems(companyId);
  if (mine.isPending) return <Skeleton active />;
  if (mine.error) return <Alert type="error" showIcon title={t(errorKey(mine.error))} />;
  if (!mine.data.length) return <Empty description={t('onboarding.checklists.emptyMine')} />;
  return (
    <Table<AssignedItem>
      rowKey="id"
      size="small"
      pagination={false}
      dataSource={mine.data}
      columns={[
        {
          title: t('onboarding.checklists.item'),
          render: (_, r) => <Link to={paths.checklist(r.checklistId)}>{r.title}</Link>,
        },
        { title: t('onboarding.checklists.employee'), dataIndex: 'employeeName' },
        {
          title: t('onboarding.templates.kind'),
          render: (_, r) => t(`onboarding.kinds.${r.checklistKind}`),
        },
        { title: t('onboarding.checklists.dueDate'), dataIndex: 'dueDate' },
      ]}
    />
  );
}

function AllTab({ companyId }: { companyId: string }): ReactElement {
  const { t } = useTranslation();
  const list = useChecklists(companyId);
  if (list.isPending) return <Skeleton active />;
  if (list.error) return <Alert type="error" showIcon title={t(errorKey(list.error))} />;
  if (!list.data.content.length) return <Empty description={t('onboarding.checklists.empty')} />;
  return (
    <Table<ChecklistSummary>
      rowKey="id"
      size="small"
      pagination={false}
      dataSource={list.data.content}
      columns={[
        {
          title: t('onboarding.checklists.employee'),
          render: (_, r) => (
            <Link to={paths.checklist(r.id)}>
              {r.employeeName} ({r.employeeCode})
            </Link>
          ),
        },
        {
          title: t('onboarding.templates.kind'),
          render: (_, r) => t(`onboarding.kinds.${r.kind}`),
        },
        { title: t('onboarding.checklists.referenceDate'), dataIndex: 'referenceDate' },
        {
          title: t('onboarding.checklists.progress'),
          render: (_, r) => `${String(r.resolvedItems)}/${String(r.totalItems)}`,
        },
        {
          title: t('onboarding.checklists.status'),
          render: (_, r) => <Tag>{t(`onboarding.statuses.${r.status}`)}</Tag>,
        },
      ]}
    />
  );
}

export function ChecklistsPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId, isPending } = useWorkingCompany();
  if (isPending) return <Skeleton active />;
  if (!companyId) return <Empty />;
  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold">{t('onboarding.checklists.title')}</h1>
      <Tabs
        items={[
          {
            key: 'mine',
            label: t('onboarding.checklists.mineTab'),
            children: <MineTab companyId={companyId} />,
          },
          {
            key: 'all',
            label: t('onboarding.checklists.allTab'),
            children: <AllTab companyId={companyId} />,
          },
        ]}
      />
    </section>
  );
}

export function ChecklistDetailPage(): ReactElement {
  const { t } = useTranslation();
  const { id } = useParams();
  const query = useChecklist(id);
  if (query.isPending) return <Skeleton active />;
  if (query.error) return <Alert type="error" showIcon title={t(errorKey(query.error))} />;
  return <ChecklistPanel checklist={query.data} />;
}
