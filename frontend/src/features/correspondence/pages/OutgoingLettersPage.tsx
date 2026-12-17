import { PlusOutlined } from '@ant-design/icons';
import { Button, Empty, Input, Select, Skeleton, Table, Tabs } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { formatDate } from '../../../shared/ui/dates';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import {
  OUTGOING_STATUSES,
  useOutgoingLetters,
  type LetterStatus,
  type OutgoingFilter,
  type OutgoingLetterSummary,
} from '../api/useCorrespondence';
import { ErrorAlert } from '../components/ErrorAlert';
import { LetterStatusTag } from '../components/LetterStatusTag';
import { OutgoingDraftModal } from '../components/OutgoingDraftModal';

const PAGE_SIZE = 20;

function outgoingColumns(t: TFunction): ColumnsType<OutgoingLetterSummary> {
  return [
    {
      title: t('correspondence.outgoing.columns.number'),
      key: 'formattedNumber',
      render: (_, row) => (
        <Link to={paths.outgoingLetter(row.id)}>
          {row.formattedNumber ?? (
            <span className="text-text-muted">{t('correspondence.outgoing.pendingNumber')}</span>
          )}
        </Link>
      ),
    },
    {
      title: t('correspondence.outgoing.columns.date'),
      key: 'date',
      render: (_, row) => formatDate(row.publishedAt ?? row.numberedAt ?? row.createdAt),
    },
    {
      title: t('correspondence.outgoing.columns.subject'),
      dataIndex: 'subject',
      key: 'subject',
      render: (subject: string, row) => <Link to={paths.outgoingLetter(row.id)}>{subject}</Link>,
    },
    {
      title: t('correspondence.outgoing.columns.recipient'),
      dataIndex: 'recipient',
      key: 'recipient',
    },
    {
      title: t('correspondence.outgoing.columns.author'),
      dataIndex: 'authorName',
      key: 'authorName',
      render: (val?: string | null) => val ?? '—',
    },
    {
      title: t('correspondence.outgoing.columns.status'),
      dataIndex: 'status',
      key: 'status',
      render: (status: LetterStatus) => <LetterStatusTag status={status} />,
    },
  ];
}

function yearOptions(): { value: number; label: string }[] {
  const current = new Date().getFullYear();
  return [current - 1, current, current + 1, current + 2].map((y) => ({
    value: y,
    label: String(y),
  }));
}

function OutgoingFiltersBar({
  filter,
  onPatch,
}: {
  filter: OutgoingFilter;
  onPatch: (patch: Partial<OutgoingFilter>) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <Input.Search
        allowClear
        placeholder={t('correspondence.outgoing.searchPlaceholder')}
        className="max-w-sm"
        onSearch={(val) => {
          onPatch({ q: val.trim() || undefined });
        }}
      />
      <Select
        allowClear
        placeholder={t('correspondence.outgoing.allStatuses')}
        className="w-44"
        value={filter.status}
        options={OUTGOING_STATUSES.map((s) => ({
          value: s,
          label: t(`correspondence.statuses.${s}`),
        }))}
        onChange={(val) => {
          onPatch({ status: val });
        }}
      />
      <Select
        allowClear
        placeholder={t('correspondence.outgoing.allYears')}
        className="w-36"
        value={filter.year}
        options={yearOptions()}
        onChange={(val) => {
          onPatch({ year: val });
        }}
      />
    </div>
  );
}

function OutgoingTableBody({
  isLoading,
  isFetching,
  data,
  onPageChange,
}: {
  isLoading: boolean;
  isFetching: boolean;
  data: ReturnType<typeof useOutgoingLetters>['data'];
  onPageChange: (nextPage: number) => void;
}): ReactElement {
  const { t } = useTranslation();
  if (isLoading) return <Skeleton active />;
  if (!data || data.content.length === 0) {
    return <Empty description={t('correspondence.outgoing.empty')} />;
  }
  return (
    <Table
      rowKey="id"
      dataSource={data.content}
      loading={isFetching}
      columns={outgoingColumns(t)}
      scroll={{ x: true }}
      pagination={{
        current: data.page + 1,
        pageSize: data.size,
        total: data.totalElements,
        onChange: (next) => {
          onPageChange(next - 1);
        },
      }}
    />
  );
}

function OutgoingHeader({ canAdd, onAdd }: { canAdd: boolean; onAdd: () => void }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <h1 className="m-0 text-xl font-semibold text-text">{t('correspondence.outgoing.title')}</h1>
      {canAdd ? (
        <Button type="primary" icon={<PlusOutlined />} onClick={onAdd}>
          {t('correspondence.outgoing.add')}
        </Button>
      ) : null}
    </div>
  );
}

export function OutgoingLettersPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const [filter, setFilter] = useState<OutgoingFilter>({});
  const [page, setPage] = useState(0);
  const [draftOpen, setDraftOpen] = useState(false);
  const list = useOutgoingLetters(companyId, filter, page, PAGE_SIZE);
  const canAdd = Boolean(companyId && can(me.data, companyId, 'CORRESPONDENCE:CREATE'));

  const patchFilter = (patch: Partial<OutgoingFilter>): void => {
    setPage(0);
    setFilter((prev) => ({ ...prev, ...patch }));
  };

  return (
    <div>
      <OutgoingHeader
        canAdd={canAdd}
        onAdd={() => {
          setDraftOpen(true);
        }}
      />
      <Tabs
        activeKey={filter.mineOnly ? 'mine' : 'all'}
        onChange={(key) => {
          patchFilter({ mineOnly: key === 'mine' ? true : undefined });
        }}
        items={[
          { key: 'all', label: t('correspondence.outgoing.tabs.all') },
          { key: 'mine', label: t('correspondence.outgoing.tabs.mine') },
        ]}
      />
      <OutgoingFiltersBar filter={filter} onPatch={patchFilter} />
      <ErrorAlert error={list.error} />
      <OutgoingTableBody
        isLoading={list.isLoading}
        isFetching={list.isFetching}
        data={list.data}
        onPageChange={setPage}
      />
      {companyId ? (
        <OutgoingDraftModal
          open={draftOpen}
          companyId={companyId}
          onClose={() => {
            setDraftOpen(false);
          }}
        />
      ) : null}
    </div>
  );
}
