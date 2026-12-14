import { PlusOutlined, SettingOutlined } from '@ant-design/icons';
import { Button, Checkbox, Empty, Input, Select, Skeleton, Table, Tabs } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  ADVANCE_CATEGORIES,
  ADVANCE_STATUSES,
  useAdvances,
  type AdvanceCategory,
  type AdvanceFilter,
  type AdvanceStatus,
  type AdvanceSummary,
} from '../api/useAdvances';
import { AdvanceCreateModal } from '../components/AdvanceCreateModal';
import { AdvanceSettingsModal } from '../components/AdvanceSettingsModal';
import { AdvanceStatusTag } from '../components/AdvanceStatusTag';
import { ErrorAlert } from '../components/ErrorAlert';
import { formatDate, formatVnd } from '../components/format';

const PAGE_SIZE = 20;

function buildColumns(t: TFunction): ColumnsType<AdvanceSummary> {
  return [
    {
      title: t('advance.list.columns.code'),
      dataIndex: 'code',
      key: 'code',
      render: (code: string, row) => <Link to={paths.advance(row.id)}>{code}</Link>,
    },
    {
      title: t('advance.list.columns.requester'),
      dataIndex: 'submitterName',
      key: 'submitterName',
    },
    {
      title: t('advance.list.columns.category'),
      dataIndex: 'category',
      key: 'category',
      render: (category: AdvanceCategory) => t(`advance.categories.${category}`),
    },
    {
      title: t('advance.list.columns.purpose'),
      dataIndex: 'purpose',
      key: 'purpose',
      ellipsis: true,
    },
    {
      title: t('advance.list.columns.requestedAmount'),
      dataIndex: 'requestedAmount',
      key: 'requestedAmount',
      render: (value: number) => formatVnd(value),
    },
    {
      title: t('advance.list.columns.disbursedAmount'),
      dataIndex: 'disbursedAmount',
      key: 'disbursedAmount',
      render: (value?: number | null) => formatVnd(value),
    },
    {
      title: t('advance.list.columns.status'),
      key: 'status',
      render: (_, row) => <AdvanceStatusTag status={row.status} overdue={row.overdue} />,
    },
    {
      title: t('advance.list.columns.dueDate'),
      dataIndex: 'settlementDueDate',
      key: 'settlementDueDate',
      render: (value?: string | null) => formatDate(value),
    },
  ];
}

function AdvanceFiltersBar({
  filter,
  onChange,
}: {
  filter: AdvanceFilter;
  onChange: (patch: Partial<AdvanceFilter>) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <Input.Search
        allowClear
        className="w-64"
        placeholder={t('advance.list.searchPlaceholder')}
        onSearch={(value) => {
          onChange({ q: value.trim() || undefined });
        }}
      />
      <Select
        allowClear
        className="w-48"
        placeholder={t('advance.list.allCategories')}
        value={filter.category}
        options={ADVANCE_CATEGORIES.map((category) => ({
          value: category,
          label: t(`advance.categories.${category}`),
        }))}
        onChange={(value: AdvanceCategory | undefined) => {
          onChange({ category: value });
        }}
      />
      <Select
        allowClear
        className="w-48"
        placeholder={t('advance.list.allStatuses')}
        value={filter.status}
        options={ADVANCE_STATUSES.map((status) => ({
          value: status,
          label: t(`advance.statuses.${status}`),
        }))}
        onChange={(value: AdvanceStatus | undefined) => {
          onChange({ status: value });
        }}
      />
      <Checkbox
        checked={Boolean(filter.overdueOnly)}
        onChange={(e) => {
          onChange({ overdueOnly: e.target.checked || undefined });
        }}
      >
        {t('advance.list.overdueOnly')}
      </Checkbox>
    </div>
  );
}

function AdvanceListHeader({
  canConfigure,
  canCreate,
  onOpenSettings,
  onOpenCreate,
}: {
  canConfigure: boolean;
  canCreate: boolean;
  onOpenSettings: () => void;
  onOpenCreate: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
      <div>
        <h1 className="m-0 text-xl font-semibold">{t('advance.list.title')}</h1>
        <p className="m-0 mt-1 text-sm text-slate-500">{t('advance.list.subtitle')}</p>
      </div>
      <div className="flex flex-wrap gap-2">
        {canConfigure ? (
          <Button icon={<SettingOutlined />} onClick={onOpenSettings}>
            {t('advance.list.settingsButton')}
          </Button>
        ) : null}
        {canCreate ? (
          <Button type="primary" icon={<PlusOutlined />} onClick={onOpenCreate}>
            {t('advance.list.newButton')}
          </Button>
        ) : null}
      </div>
    </div>
  );
}

function AdvanceListModals({
  companyId,
  createOpen,
  settingsOpen,
  onCloseCreate,
  onCloseSettings,
  onCreated,
}: {
  companyId: string | undefined;
  createOpen: boolean;
  settingsOpen: boolean;
  onCloseCreate: () => void;
  onCloseSettings: () => void;
  onCreated: (created: { id: string }) => void;
}): ReactElement | null {
  if (!companyId) return null;
  return (
    <>
      <AdvanceCreateModal
        companyId={companyId}
        open={createOpen}
        onClose={onCloseCreate}
        onCreated={onCreated}
      />
      <AdvanceSettingsModal companyId={companyId} open={settingsOpen} onClose={onCloseSettings} />
    </>
  );
}

function AdvanceListBody({
  list,
  page,
  onPageChange,
}: {
  list: ReturnType<typeof useAdvances>;
  page: number;
  onPageChange: (nextPage: number) => void;
}): ReactElement {
  const { t } = useTranslation();
  if (list.isLoading) return <Skeleton active paragraph={{ rows: 6 }} />;
  return (
    <Table<AdvanceSummary>
      rowKey="id"
      columns={buildColumns(t)}
      dataSource={list.data?.content ?? []}
      loading={list.isFetching}
      locale={{ emptyText: <Empty description={t('advance.list.empty')} /> }}
      pagination={{
        current: page + 1,
        pageSize: PAGE_SIZE,
        total: list.data?.totalElements ?? 0,
        onChange: (nextPage) => {
          onPageChange(nextPage - 1);
        },
      }}
    />
  );
}

function AdvanceListTabs({
  tab,
  onChange,
}: {
  tab: 'all' | 'unsettled';
  onChange: (next: 'all' | 'unsettled') => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <Tabs
      activeKey={tab}
      onChange={(key) => {
        onChange(key as 'all' | 'unsettled');
      }}
      items={[
        { key: 'all', label: t('advance.list.tabs.all') },
        { key: 'unsettled', label: t('advance.list.tabs.unsettled') },
      ]}
    />
  );
}

function useAdvanceListState() {
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const [tab, setTab] = useState<'all' | 'unsettled'>('all');
  const [filter, setFilter] = useState<AdvanceFilter>({});
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const list = useAdvances(
    companyId,
    { ...filter, unsettledOnly: tab === 'unsettled' ? true : undefined },
    page,
    PAGE_SIZE,
  );
  return {
    me,
    companyId,
    tab,
    setTab,
    filter,
    setFilter,
    page,
    setPage,
    createOpen,
    setCreateOpen,
    settingsOpen,
    setSettingsOpen,
    list,
  };
}

export function AdvanceListPage(): ReactElement {
  const navigate = useNavigate();
  const s = useAdvanceListState();
  return (
    <div>
      <AdvanceListHeader
        canConfigure={Boolean(s.companyId) && can(s.me.data, s.companyId, 'ADVANCES:UPDATE')}
        canCreate={Boolean(s.companyId) && can(s.me.data, s.companyId, 'ADVANCES:CREATE')}
        onOpenSettings={() => {
          s.setSettingsOpen(true);
        }}
        onOpenCreate={() => {
          s.setCreateOpen(true);
        }}
      />
      <AdvanceListTabs
        tab={s.tab}
        onChange={(next) => {
          s.setTab(next);
          s.setPage(0);
        }}
      />
      <AdvanceFiltersBar
        filter={s.filter}
        onChange={(patch) => {
          s.setFilter((prev) => ({ ...prev, ...patch }));
          s.setPage(0);
        }}
      />
      <ErrorAlert error={s.list.error} />
      <AdvanceListBody list={s.list} page={s.page} onPageChange={s.setPage} />
      <AdvanceListModals
        companyId={s.companyId}
        createOpen={s.createOpen}
        settingsOpen={s.settingsOpen}
        onCloseCreate={() => {
          s.setCreateOpen(false);
        }}
        onCloseSettings={() => {
          s.setSettingsOpen(false);
        }}
        onCreated={(created) => {
          s.setCreateOpen(false);
          void navigate(paths.advance(created.id));
        }}
      />
    </div>
  );
}
