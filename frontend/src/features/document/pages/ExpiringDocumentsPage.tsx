import { Button, Empty, Segmented, Skeleton, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { useExpiringDocuments, type ExpiringDocument } from '../api/useDocuments';
import { DocumentTypesModal } from '../components/DocumentTypesModal';
import { ErrorAlert } from '../components/ErrorAlert';

function buildExpiringColumns(t: TFunction): ColumnsType<ExpiringDocument> {
  return [
    {
      title: t('document.columns.employee'),
      key: 'employee',
      render: (_, row) => (
        <Link to={paths.employee(row.employeeId)}>
          {row.employeeName} · {row.employeeCode}
        </Link>
      ),
    },
    {
      title: t('document.columns.type'),
      dataIndex: 'docTypeName',
      key: 'docTypeName',
      render: (name: string, row) => (
        <Space>
          <span>{name}</span>
          {row.sensitive && <Tag color="red">{t('document.types.sensitive')}</Tag>}
        </Space>
      ),
    },
    {
      title: t('document.columns.file'),
      dataIndex: 'originalName',
      key: 'originalName',
      render: (name: string, row) =>
        row.canAccess ? (
          <span>{name}</span>
        ) : (
          <span className="text-text-muted">{t('document.list.sensitiveHidden')}</span>
        ),
    },
    { title: t('document.columns.expiresAt'), dataIndex: 'expiresAt', key: 'expiresAt' },
    {
      title: t('document.columns.daysRemaining'),
      dataIndex: 'daysRemaining',
      key: 'daysRemaining',
      render: (value: number, row) => (
        <Tag color={row.expiryStatus === 'EXPIRED' ? 'red' : 'orange'}>
          {t('document.expiring.daysUnit', { count: value })}
        </Tag>
      ),
    },
  ];
}

function ExpiringHeader(props: {
  days: number;
  canManageTypes: boolean;
  onDaysChange: (days: number) => void;
  onOpenTypes: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <h1 className="text-xl font-semibold">{t('document.expiring.title')}</h1>
      <div className="flex flex-wrap items-center gap-2">
        <Segmented
          aria-label={t('document.expiring.title')}
          value={props.days}
          onChange={props.onDaysChange}
          options={[
            { label: t('document.expiring.withinDays', { days: 30 }), value: 30 },
            { label: t('document.expiring.withinDays', { days: 60 }), value: 60 },
            { label: t('document.expiring.withinDays', { days: 90 }), value: 90 },
          ]}
        />
        {props.canManageTypes && (
          <Button onClick={props.onOpenTypes}>{t('document.expiring.manageTypes')}</Button>
        )}
      </div>
    </div>
  );
}

export function ExpiringDocumentsPage(): ReactElement {
  const { t } = useTranslation();
  const me = useMe();
  const { companyId, isPending } = useWorkingCompany();
  const [days, setDays] = useState<number>(30);
  const [typesOpen, setTypesOpen] = useState(false);

  const list = useExpiringDocuments(companyId, days);
  const canManageTypes = companyId ? can(me.data, companyId, 'DOCUMENTS:UPDATE') : false;

  if (isPending) {
    return <Skeleton active />;
  }
  if (!companyId) {
    return <Empty />;
  }

  return (
    <section>
      <ExpiringHeader
        days={days}
        canManageTypes={canManageTypes}
        onDaysChange={setDays}
        onOpenTypes={() => {
          setTypesOpen(true);
        }}
      />
      <ErrorAlert error={list.error} />
      {list.isLoading ? (
        <Skeleton active />
      ) : (
        <Table
          rowKey="id"
          dataSource={list.data ?? []}
          columns={buildExpiringColumns(t)}
          pagination={false}
          locale={{ emptyText: t('document.expiring.empty') }}
        />
      )}
      {typesOpen && (
        <DocumentTypesModal
          companyId={companyId}
          open={typesOpen}
          onClose={() => {
            setTypesOpen(false);
          }}
        />
      )}
    </section>
  );
}
