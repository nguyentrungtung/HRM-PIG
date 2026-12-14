import { Button, Empty, Input, Select, Skeleton, Table } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useUnits, type Unit } from '../../organization';
import { useWorkingCompany } from '../../workspace';
import {
  ASSET_STATUSES,
  MAX_LABELS,
  useAssetTypes,
  useAssets,
  type Asset,
  type AssetFilter,
} from '../api/useAssets';
import { AssetFormModal } from '../components/AssetFormModal';
import { AssetPlace } from '../components/AssetPlace';
import { AssetStatusTag } from '../components/AssetStatusTag';
import { AssetTypesModal } from '../components/AssetTypesModal';
import { ErrorAlert } from '../components/ErrorAlert';

const PAGE_SIZE = 20;

function buildColumns(t: TFunction, units: readonly Unit[]): ColumnsType<Asset> {
  return [
    {
      title: t('asset.columns.code'),
      dataIndex: 'code',
      key: 'code',
      render: (code: string, row) => <Link to={paths.asset(row.id)}>{code}</Link>,
    },
    { title: t('asset.columns.name'), dataIndex: 'name', key: 'name' },
    { title: t('asset.columns.type'), dataIndex: 'typeName', key: 'typeName' },
    {
      title: t('asset.columns.status'),
      key: 'status',
      render: (_, row) => <AssetStatusTag status={row.status} />,
    },
    {
      title: t('asset.columns.place'),
      key: 'place',
      render: (_, row) => <AssetPlace asset={row} units={units} />,
    },
    { title: t('asset.columns.since'), dataIndex: 'since', key: 'since' },
  ];
}

function Filters(props: {
  companyId: string;
  filter: AssetFilter;
  units: readonly Unit[];
  onChange: (filter: AssetFilter) => void;
}): ReactElement {
  const { t } = useTranslation();
  const types = useAssetTypes(props.companyId, true);
  const { filter, onChange } = props;
  return (
    <div className="mb-3 flex flex-wrap gap-2">
      <Input.Search
        allowClear
        className="w-64"
        aria-label={t('asset.list.search')}
        placeholder={t('asset.list.search')}
        onSearch={(q) => {
          onChange({ ...filter, q });
        }}
      />
      <Select
        allowClear
        className="w-48"
        aria-label={t('asset.columns.type')}
        placeholder={t('asset.list.allTypes')}
        value={filter.typeId}
        onChange={(typeId?: string) => {
          onChange({ ...filter, typeId });
        }}
        options={(types.data ?? []).map((type) => ({ value: type.id, label: type.name }))}
      />
      <Select
        allowClear
        className="w-40"
        aria-label={t('asset.columns.status')}
        placeholder={t('asset.list.allStatuses')}
        value={filter.status}
        onChange={(status?: AssetFilter['status']) => {
          onChange({ ...filter, status });
        }}
        options={ASSET_STATUSES.map((s) => ({ value: s, label: t(`asset.status.${s}`) }))}
      />
      <Select
        allowClear
        showSearch={{ optionFilterProp: 'label' }}
        className="w-56"
        aria-label={t('asset.assign.unit')}
        placeholder={t('asset.list.allUnits')}
        value={filter.unitId}
        onChange={(unitId?: string) => {
          onChange({ ...filter, unitId });
        }}
        options={props.units.map((u) => ({ value: u.id, label: u.name }))}
      />
    </div>
  );
}

function ListHeader(props: {
  selected: number;
  canCreate: boolean;
  canManageTypes: boolean;
  onPrint: () => void;
  onTypes: () => void;
  onAdd: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <h1 className="text-xl font-semibold">{t('asset.list.title')}</h1>
      <div className="flex flex-wrap gap-2">
        <Button
          disabled={props.selected === 0}
          title={t('asset.list.printHint', { max: MAX_LABELS })}
          onClick={props.onPrint}
        >
          {t('asset.list.print', { count: props.selected })}
        </Button>
        {props.canManageTypes && <Button onClick={props.onTypes}>{t('asset.list.types')}</Button>}
        {props.canCreate && (
          <Button type="primary" onClick={props.onAdd}>
            {t('asset.list.add')}
          </Button>
        )}
      </div>
    </div>
  );
}

function AssetTable(props: {
  companyId: string;
  filter: AssetFilter;
  units: readonly Unit[];
  selected: string[];
  onSelect: (ids: string[]) => void;
}): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const [page, setPage] = useState(0);
  const list = useAssets(props.companyId, props.filter, page, PAGE_SIZE);
  return (
    <>
      <ErrorAlert error={list.error} />
      <Table
        rowKey="id"
        loading={list.isLoading}
        dataSource={list.data?.content ?? []}
        columns={buildColumns(t, props.units)}
        locale={{ emptyText: t('asset.list.empty') }}
        rowSelection={{
          selectedRowKeys: props.selected,
          preserveSelectedRowKeys: true,
          onChange: (keys) => {
            if (keys.length > MAX_LABELS) {
              notify.error('asset.list.tooMany', { max: MAX_LABELS });
              return;
            }
            props.onSelect(keys.map(String));
          },
        }}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: list.data?.totalElements ?? 0,
          showSizeChanger: false,
          onChange: (p) => {
            setPage(p - 1);
          },
        }}
      />
    </>
  );
}

function AssetRegister({ companyId }: { companyId: string }): ReactElement {
  const navigate = useNavigate();
  const me = useMe();
  const [filter, setFilter] = useState<AssetFilter>({});
  const [selected, setSelected] = useState<string[]>([]);
  const [typesOpen, setTypesOpen] = useState(false);
  const [creating, setCreating] = useState(false);
  const units = useUnits(companyId).data ?? [];

  return (
    <section>
      <ListHeader
        selected={selected.length}
        canCreate={can(me.data, companyId, 'ASSETS:CREATE')}
        canManageTypes={can(me.data, companyId, 'ASSETS:UPDATE')}
        onPrint={() => {
          void navigate(paths.assetLabels(selected));
        }}
        onTypes={() => {
          setTypesOpen(true);
        }}
        onAdd={() => {
          setCreating(true);
        }}
      />
      <Filters companyId={companyId} filter={filter} units={units} onChange={setFilter} />
      {/* A new filter starts again from the first page. */}
      <AssetTable
        key={JSON.stringify(filter)}
        companyId={companyId}
        filter={filter}
        units={units}
        selected={selected}
        onSelect={setSelected}
      />
      {typesOpen && (
        <AssetTypesModal
          companyId={companyId}
          open={typesOpen}
          onClose={() => {
            setTypesOpen(false);
          }}
        />
      )}
      {creating && (
        <AssetFormModal
          companyId={companyId}
          onClose={() => {
            setCreating(false);
          }}
          onSaved={(asset) => {
            void navigate(paths.asset(asset.id));
          }}
        />
      )}
    </section>
  );
}

/** The company's asset register: filter, add, choose assets to print labels for (US-37). */
export function AssetListPage(): ReactElement {
  const { companyId, isPending } = useWorkingCompany();
  if (isPending) {
    return <Skeleton active />;
  }
  if (!companyId) {
    return <Empty />;
  }
  return <AssetRegister key={companyId} companyId={companyId} />;
}
