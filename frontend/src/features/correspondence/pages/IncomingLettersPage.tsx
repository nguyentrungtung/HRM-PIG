import { PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Checkbox, Empty, Input, Select, Skeleton, Table } from 'antd';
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
  INCOMING_STATUSES,
  useIncomingLetters,
  type IncomingFilter,
  type IncomingLetterDetail,
  type IncomingLetterSummary,
  type LetterStatus,
} from '../api/useCorrespondence';
import { ErrorAlert } from '../components/ErrorAlert';
import { LetterStatusTag } from '../components/LetterStatusTag';
import { RegisterIncomingModal } from '../components/RegisterIncomingModal';

const PAGE_SIZE = 20;

function buildColumns(t: TFunction): ColumnsType<IncomingLetterSummary> {
  return [
    {
      title: t('correspondence.incoming.columns.number'),
      dataIndex: 'formattedNumber',
      key: 'formattedNumber',
      render: (num: string, row) => <Link to={paths.incomingLetter(row.id)}>{num}</Link>,
    },
    {
      title: t('correspondence.incoming.columns.originalNumber'),
      dataIndex: 'originalNumber',
      key: 'originalNumber',
    },
    {
      title: t('correspondence.incoming.columns.receivedDate'),
      dataIndex: 'receivedDate',
      key: 'receivedDate',
      render: (val: string) => formatDate(val),
    },
    {
      title: t('correspondence.incoming.columns.sender'),
      dataIndex: 'sender',
      key: 'sender',
      ellipsis: true,
    },
    {
      title: t('correspondence.incoming.columns.subject'),
      dataIndex: 'subject',
      key: 'subject',
      ellipsis: true,
    },
    {
      title: t('correspondence.incoming.columns.assignees'),
      dataIndex: 'currentAssignees',
      key: 'currentAssignees',
      render: (val?: string | null) => val ?? '—',
    },
    {
      title: t('correspondence.incoming.columns.dueDate'),
      dataIndex: 'nextDueDate',
      key: 'nextDueDate',
      render: (val?: string | null) => formatDate(val),
    },
    {
      title: t('correspondence.incoming.columns.status'),
      key: 'status',
      render: (_, row) => (
        <LetterStatusTag status={row.status} overdue={row.hasOverdueAssignment} />
      ),
    },
  ];
}

function IncomingFiltersBar({
  filter,
  onPatch,
}: {
  filter: IncomingFilter;
  onPatch: (patch: Partial<IncomingFilter>) => void;
}): ReactElement {
  const { t } = useTranslation();
  const currentYear = new Date().getFullYear();
  const yearOptions = [currentYear - 1, currentYear, currentYear + 1].map((y) => ({
    value: y,
    label: String(y),
  }));
  return (
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <Input.Search
        allowClear
        className="w-72"
        placeholder={t('correspondence.incoming.searchPlaceholder')}
        onSearch={(val) => {
          onPatch({ q: val.trim() || undefined });
        }}
      />
      <Select
        allowClear
        className="w-44"
        placeholder={t('correspondence.incoming.allStatuses')}
        value={filter.status}
        options={INCOMING_STATUSES.map((s) => ({
          value: s,
          label: t(`correspondence.statuses.${s}`),
        }))}
        onChange={(val: LetterStatus | undefined) => {
          onPatch({ status: val });
        }}
      />
      <Select
        allowClear
        className="w-32"
        placeholder={t('correspondence.incoming.allYears')}
        value={filter.year}
        options={yearOptions}
        onChange={(val: number | undefined) => {
          onPatch({ year: val });
        }}
      />
      <Checkbox
        checked={Boolean(filter.overdueOnly)}
        onChange={(e) => {
          onPatch({ overdueOnly: e.target.checked ? true : undefined });
        }}
      >
        {t('correspondence.incoming.overdueOnly')}
      </Checkbox>
    </div>
  );
}

function buildPagination(
  data: NonNullable<ReturnType<typeof useIncomingLetters>['data']>,
  onPageChange: (nextPage: number) => void,
) {
  return {
    current: data.page + 1,
    pageSize: data.size,
    total: data.totalElements,
    onChange: (next: number) => {
      onPageChange(next - 1);
    },
  };
}

function IncomingTableBody({
  isLoading,
  isFetching,
  data,
  onPageChange,
}: {
  isLoading: boolean;
  isFetching: boolean;
  data: ReturnType<typeof useIncomingLetters>['data'];
  onPageChange: (nextPage: number) => void;
}): ReactElement {
  const { t } = useTranslation();
  if (isLoading) return <Skeleton active />;
  if (!data || data.content.length === 0) {
    return <Empty description={t('correspondence.incoming.empty')} />;
  }
  return (
    <Table
      rowKey="id"
      dataSource={data.content}
      loading={isFetching}
      columns={buildColumns(t)}
      scroll={{ x: true }}
      pagination={buildPagination(data, onPageChange)}
    />
  );
}

function RegisteredNotice({
  letter,
  onDismiss,
}: {
  letter: IncomingLetterDetail | null;
  onDismiss: () => void;
}): ReactElement | null {
  const { t } = useTranslation();
  if (!letter) return null;
  return (
    <Alert
      type="success"
      showIcon
      closable={{ onClose: onDismiss }}
      className="mb-4"
      title={t('correspondence.incoming.registeredNumberNotice', {
        number: letter.formattedNumber,
      })}
      description={<Link to={paths.incomingLetter(letter.id)}>{letter.subject}</Link>}
    />
  );
}

function IncomingHeader({ canAdd, onAdd }: { canAdd: boolean; onAdd: () => void }): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <h1 className="m-0 text-xl font-semibold text-text">{t('correspondence.incoming.title')}</h1>
      {canAdd ? (
        <Button type="primary" icon={<PlusOutlined />} onClick={onAdd}>
          {t('correspondence.incoming.add')}
        </Button>
      ) : null}
    </div>
  );
}

export function IncomingLettersPage(): ReactElement {
  const me = useMe();
  const { companyId } = useWorkingCompany();
  const [filter, setFilter] = useState<IncomingFilter>({});
  const [page, setPage] = useState(0);
  const [registerOpen, setRegisterOpen] = useState(false);
  const [lastRegistered, setLastRegistered] = useState<IncomingLetterDetail | null>(null);
  const list = useIncomingLetters(companyId, filter, page, PAGE_SIZE);
  const canAdd = Boolean(companyId && can(me.data, companyId, 'CORRESPONDENCE:CREATE'));

  return (
    <div>
      <IncomingHeader
        canAdd={canAdd}
        onAdd={() => {
          setRegisterOpen(true);
        }}
      />
      <RegisteredNotice
        letter={lastRegistered}
        onDismiss={() => {
          setLastRegistered(null);
        }}
      />
      <IncomingFiltersBar
        filter={filter}
        onPatch={(patch) => {
          setPage(0);
          setFilter((prev) => ({ ...prev, ...patch }));
        }}
      />
      <ErrorAlert error={list.error} />
      <IncomingTableBody
        isLoading={list.isLoading}
        isFetching={list.isFetching}
        data={list.data}
        onPageChange={setPage}
      />
      {companyId ? (
        <RegisterIncomingModal
          open={registerOpen}
          companyId={companyId}
          onClose={() => {
            setRegisterOpen(false);
          }}
          onRegistered={setLastRegistered}
        />
      ) : null}
    </div>
  );
}
