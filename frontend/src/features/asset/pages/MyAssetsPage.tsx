import { Table } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useMyAssets, type Asset } from '../api/useAssets';
import { AssetStatusTag } from '../components/AssetStatusTag';
import { ErrorAlert } from '../components/ErrorAlert';

/** The assets the caller holds — read only (US-39 AC5). */
export function MyAssetsPage(): ReactElement {
  const { t } = useTranslation();
  const mine = useMyAssets();
  const columns: ColumnsType<Asset> = [
    { title: t('asset.columns.code'), dataIndex: 'code', key: 'code' },
    { title: t('asset.columns.name'), dataIndex: 'name', key: 'name' },
    { title: t('asset.columns.type'), dataIndex: 'typeName', key: 'typeName' },
    { title: t('asset.columns.serial'), dataIndex: 'serial', key: 'serial' },
    {
      title: t('asset.columns.status'),
      key: 'status',
      render: (_, row) => <AssetStatusTag status={row.status} />,
    },
    { title: t('asset.columns.since'), dataIndex: 'since', key: 'since' },
  ];
  return (
    <section>
      <h1 className="mb-4 text-xl font-semibold">{t('asset.mine.title')}</h1>
      <ErrorAlert error={mine.error} />
      <Table
        rowKey="id"
        loading={mine.isLoading}
        dataSource={mine.data ?? []}
        columns={columns}
        pagination={false}
        locale={{ emptyText: t('asset.mine.empty') }}
      />
    </section>
  );
}
