import { Empty, Segmented, Skeleton, Table, Tag, Alert } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { paths } from '../../../shared/paths';
import { useWorkingCompany } from '../../workspace';
import { errorKey } from '../api/errors';
import { useExpiringContracts, type ExpiringContract } from '../api/useContracts';

function columns(t: TFunction): ColumnsType<ExpiringContract> {
  return [
    {
      title: t('employee.contracts.employee'),
      key: 'employee',
      render: (_, row) => (
        <Link to={paths.employee(row.employeeId)}>
          {row.employeeName} · {row.employeeCode}
        </Link>
      ),
    },
    { title: t('employee.contracts.number'), dataIndex: 'number', key: 'number' },
    {
      title: t('employee.contracts.type'),
      dataIndex: 'type',
      key: 'type',
      render: (value: ExpiringContract['type']) => t(`employee.contracts.types.${value}`),
    },
    {
      title: t('employee.contracts.endDate'),
      dataIndex: 'endDate',
      key: 'endDate',
      render: (value: string) => dayjs(value).format('DD/MM/YYYY'),
    },
    {
      title: t('employee.contracts.daysRemaining'),
      dataIndex: 'daysRemaining',
      key: 'daysRemaining',
      render: (value: number) => (
        <Tag color={value <= 30 ? 'orange' : 'blue'}>
          {t('employee.contracts.days', { count: value })}
        </Tag>
      ),
    },
  ];
}

/** Running contracts ending within 30/60/90 days in the working company (US-07). */
export function ExpiringContractsPage(): ReactElement {
  const { t } = useTranslation();
  const { companyId, isPending } = useWorkingCompany();
  const [days, setDays] = useState<number>(30);
  const list = useExpiringContracts(companyId, days);
  if (isPending) {
    return <Skeleton active />;
  }
  if (!companyId) {
    return <Empty />;
  }
  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold">{t('employee.contracts.expiringTitle')}</h1>
        <Segmented
          aria-label={t('employee.contracts.expiringTitle')}
          value={days}
          onChange={setDays}
          options={[30, 60, 90].map((d) => ({
            label: t('employee.contracts.within', { days: d }),
            value: d,
          }))}
        />
      </div>
      {list.error && <Alert type="error" showIcon title={t(errorKey(list.error))} />}
      {list.isLoading ? (
        <Skeleton active />
      ) : (
        <Table<ExpiringContract>
          rowKey="id"
          dataSource={list.data ?? []}
          columns={columns(t)}
          pagination={false}
          locale={{ emptyText: t('employee.contracts.expiringEmpty') }}
        />
      )}
    </section>
  );
}
