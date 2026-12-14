import { Button, Descriptions, Empty, Image, Result, Skeleton, Table, Upload } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { formatDate } from '../../../shared/ui/dates';
import { RichTextDisplay } from '../../../shared/ui/RichTextDisplay';
import { Link, useParams } from 'react-router';
import { paths } from '../../../shared/paths';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useUnits, type Unit } from '../../organization';
import { isNoAccess } from '../api/errors';
import {
  MAX_PHOTO_BYTES,
  assetPhotoUrl,
  useAsset,
  useAssetEvents,
  useUploadAssetPhoto,
  type Asset,
  type AssetEvent,
} from '../api/useAssets';
import {
  AssetActionModal,
  allowedChanges,
  type AssetActionKind,
} from '../components/AssetActionModal';
import { AssetFormModal } from '../components/AssetFormModal';
import { AssetPlace } from '../components/AssetPlace';
import { AssetStatusTag } from '../components/AssetStatusTag';
import { ErrorAlert } from '../components/ErrorAlert';

function useEventColumns(units: readonly Unit[]): ColumnsType<AssetEvent> {
  const { t } = useTranslation();
  return [
    { title: t('asset.detail.date'), dataIndex: 'eventDate', key: 'eventDate' },
    {
      title: t('asset.statusChange.change'),
      key: 'action',
      render: (_, row) => t(`asset.action.${row.action}`),
    },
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
    {
      title: t('asset.detail.condition'),
      key: 'condition',
      render: (_, row) => (row.condition ? t(`asset.condition.${row.condition}`) : '—'),
    },
    { title: t('asset.detail.actor'), dataIndex: 'actorEmail', key: 'actorEmail' },
    { title: t('asset.columns.note'), dataIndex: 'note', key: 'note' },
  ];
}

function PhotoBlock({ asset, canEdit }: { asset: Asset; canEdit: boolean }): ReactElement {
  const { t } = useTranslation();
  const notify = useNotify();
  const upload = useUploadAssetPhoto(asset.id);
  return (
    <div className="flex flex-col items-start gap-2">
      {asset.hasPhoto ? (
        <Image
          width={200}
          src={assetPhotoUrl(asset.id, asset.version)}
          alt={`${asset.code} ${asset.name}`}
        />
      ) : (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={t('asset.detail.noPhoto')} />
      )}
      {canEdit && (
        <Upload
          accept="image/jpeg,image/png"
          showUploadList={false}
          beforeUpload={(file) => {
            if (file.size > MAX_PHOTO_BYTES) {
              notify.error('asset.errors.photoTooLarge');
              return Upload.LIST_IGNORE;
            }
            void upload
              .mutateAsync(file)
              .then(() => {
                notify.success('asset.done.photo');
              })
              .catch(() => undefined);
            return false;
          }}
        >
          <Button loading={upload.isPending} title={t('asset.detail.photoHint')}>
            {t('asset.detail.uploadPhoto')}
          </Button>
        </Upload>
      )}
      <ErrorAlert error={upload.error} />
    </div>
  );
}

function AssetActions(props: {
  asset: Asset;
  canEdit: boolean;
  canDispose: boolean;
  onEdit: () => void;
  onAction: (kind: AssetActionKind) => void;
}): ReactElement {
  const { t } = useTranslation();
  const { asset, canEdit } = props;
  return (
    <div className="flex flex-wrap gap-2">
      <Link to={paths.assetLabels([asset.id])}>
        <Button>{t('asset.detail.printLabel')}</Button>
      </Link>
      {canEdit && asset.status !== 'DISPOSED' && (
        <Button onClick={props.onEdit}>{t('asset.detail.edit')}</Button>
      )}
      {canEdit && asset.status === 'IN_STOCK' && (
        <Button
          type="primary"
          onClick={() => {
            props.onAction('assign');
          }}
        >
          {t('asset.detail.assign')}
        </Button>
      )}
      {canEdit && asset.status === 'IN_USE' && (
        <Button
          onClick={() => {
            props.onAction('return');
          }}
        >
          {t('asset.detail.takeBack')}
        </Button>
      )}
      {canEdit && allowedChanges(asset, props.canDispose).length > 0 && (
        <Button
          onClick={() => {
            props.onAction('status');
          }}
        >
          {t('asset.detail.changeStatus')}
        </Button>
      )}
    </div>
  );
}

function AssetInfo({ asset, units }: { asset: Asset; units: readonly Unit[] }): ReactElement {
  const { t } = useTranslation();
  const text = (value: string | null | undefined): string => value ?? '—';
  return (
    <Descriptions column={1} bordered size="small" className="min-w-80 flex-1">
      <Descriptions.Item label={t('asset.columns.type')}>{asset.typeName}</Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.place')}>
        <AssetPlace asset={asset} units={units} />
      </Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.since')}>
        {formatDate(asset.since)}
      </Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.serial')}>{text(asset.serial)}</Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.value')}>
        {typeof asset.value === 'number' ? asset.value.toLocaleString('vi-VN') : '—'}
      </Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.purchaseDate')}>
        {formatDate(asset.purchaseDate)}
      </Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.supplier')}>
        {text(asset.supplier)}
      </Descriptions.Item>
      <Descriptions.Item label={t('asset.columns.note')}>
        {asset.note ? <RichTextDisplay html={asset.note} /> : text(asset.note)}
      </Descriptions.Item>
    </Descriptions>
  );
}

function AssetHistory(props: { assetId: string; units: readonly Unit[] }): ReactElement {
  const { t } = useTranslation();
  const events = useAssetEvents(props.assetId);
  const columns = useEventColumns(props.units);
  return (
    <>
      <h2 className="mb-2 text-lg font-semibold">{t('asset.detail.history')}</h2>
      <ErrorAlert error={events.error} />
      <Table
        rowKey="id"
        size="small"
        loading={events.isLoading}
        dataSource={events.data ?? []}
        columns={columns}
        pagination={false}
      />
    </>
  );
}

function AssetView({ asset }: { asset: Asset }): ReactElement {
  const me = useMe();
  const units = useUnits(asset.companyId).data ?? [];
  const [editing, setEditing] = useState(false);
  const [action, setAction] = useState<AssetActionKind | null>(null);
  const canEdit = can(me.data, asset.companyId, 'ASSETS:UPDATE');
  const canDispose = can(me.data, asset.companyId, 'ASSETS:DELETE');

  return (
    <section>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold">
          {asset.code} · {asset.name} <AssetStatusTag status={asset.status} />
        </h1>
        <AssetActions
          asset={asset}
          canEdit={canEdit}
          canDispose={canDispose}
          onEdit={() => {
            setEditing(true);
          }}
          onAction={setAction}
        />
      </div>
      <div className="mb-6 flex flex-wrap gap-6">
        <AssetInfo asset={asset} units={units} />
        <PhotoBlock asset={asset} canEdit={canEdit} />
      </div>
      <AssetHistory assetId={asset.id} units={units} />
      {editing && (
        <AssetFormModal
          companyId={asset.companyId}
          asset={asset}
          onClose={() => {
            setEditing(false);
          }}
        />
      )}
      {action && (
        <AssetActionModal
          kind={action}
          asset={asset}
          units={units}
          canDispose={canDispose}
          onClose={() => {
            setAction(null);
          }}
        />
      )}
    </section>
  );
}

/** One asset — the page its label's QR code opens (US-37 AC5/AC6). */
export function AssetDetailPage(): ReactElement {
  const { t } = useTranslation();
  const { id } = useParams();
  const asset = useAsset(id);

  if (asset.isLoading) {
    return <Skeleton active />;
  }
  if (isNoAccess(asset.error)) {
    return <Result status="403" title={t('asset.detail.noAccess')} />;
  }
  if (!asset.data) {
    return <ErrorAlert error={asset.error} />;
  }
  return <AssetView asset={asset.data} />;
}
