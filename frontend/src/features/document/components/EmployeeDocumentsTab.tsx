import { DeleteOutlined, DownloadOutlined, EyeOutlined, UploadOutlined } from '@ant-design/icons';
import { Button, Empty, Popconfirm, Select, Skeleton, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import {
  fetchDocumentDownloadUrl,
  useDeleteEmployeeDocument,
  useDocumentTypes,
  useEmployeeDocuments,
  useUploadEmployeeDocument,
  type DownloadUrl,
  type EmployeeDocument,
} from '../api/useDocuments';
import { ErrorAlert } from './ErrorAlert';
import { PreviewModal } from './PreviewModal';
import { UploadDocumentForm, type UploadFormValues } from './UploadDocumentForm';

interface Props {
  employeeId: string;
  companyId: string;
}

interface ActionContext {
  t: TFunction;
  canDelete: boolean;
  onOpen: (row: EmployeeDocument, asPreview: boolean) => void;
  onDelete: (id: string) => void;
}

function expiryTag(status: string, t: (key: string) => string): ReactElement | null {
  if (status === 'EXPIRING_SOON') {
    return <Tag color="orange">{t('document.status.EXPIRING_SOON')}</Tag>;
  }
  if (status === 'EXPIRED') {
    return <Tag color="red">{t('document.status.EXPIRED')}</Tag>;
  }
  return null;
}

function renderActionCell(row: EmployeeDocument, ctx: ActionContext): ReactElement | null {
  if (!row.canAccess) {
    return null;
  }
  return (
    <Space>
      {row.previewable && (
        <Button
          size="small"
          icon={<EyeOutlined />}
          onClick={() => {
            ctx.onOpen(row, true);
          }}
        >
          {ctx.t('document.list.preview')}
        </Button>
      )}
      <Button
        size="small"
        icon={<DownloadOutlined />}
        onClick={() => {
          ctx.onOpen(row, false);
        }}
      >
        {ctx.t('document.list.download')}
      </Button>
      {ctx.canDelete && (
        <Popconfirm
          title={ctx.t('document.list.deleteConfirm', { name: row.originalName })}
          onConfirm={() => {
            ctx.onDelete(row.id);
          }}
        >
          <Button size="small" danger icon={<DeleteOutlined />}>
            {ctx.t('document.list.delete')}
          </Button>
        </Popconfirm>
      )}
    </Space>
  );
}

function buildDocumentColumns(ctx: ActionContext): ColumnsType<EmployeeDocument> {
  return [
    {
      title: ctx.t('document.columns.type'),
      dataIndex: 'docTypeName',
      key: 'docTypeName',
      render: (name: string, row) => (
        <Space>
          <span>{name}</span>
          {row.sensitive && <Tag color="red">{ctx.t('document.types.sensitive')}</Tag>}
        </Space>
      ),
    },
    {
      title: ctx.t('document.columns.file'),
      dataIndex: 'originalName',
      key: 'originalName',
      render: (name: string, row) =>
        row.canAccess ? (
          <span>{name}</span>
        ) : (
          <span className="text-text-muted">{ctx.t('document.list.sensitiveHidden')}</span>
        ),
    },
    {
      title: ctx.t('document.columns.issuedDate'),
      dataIndex: 'issuedDate',
      key: 'issuedDate',
      render: (v: string | null | undefined) => v ?? '—',
    },
    {
      title: ctx.t('document.columns.expiresAt'),
      dataIndex: 'expiresAt',
      key: 'expiresAt',
      render: (v: string | null | undefined, row) => (
        <Space>
          <span>{v ?? '—'}</span>
          {expiryTag(row.expiryStatus, ctx.t)}
        </Space>
      ),
    },
    { key: 'actions', render: (_, row) => renderActionCell(row, ctx) },
  ];
}

function openDocumentTarget(
  row: EmployeeDocument,
  asPreview: boolean,
  onPreview: (target: DownloadUrl) => void,
  onError: (err: Error) => void,
): void {
  void fetchDocumentDownloadUrl(row.id)
    .then((target) => {
      if (asPreview && target.previewable) {
        onPreview(target);
      } else {
        window.open(target.url, '_blank', 'noopener,noreferrer');
      }
    })
    .catch((err: unknown) => {
      onError(err instanceof Error ? err : new Error('Failed'));
    });
}

function useEmployeeDocsController(employeeId: string, companyId: string) {
  const notify = useNotify();
  const me = useMe();
  const [filterTypeId, setFilterTypeId] = useState<string | undefined>(undefined);
  const [showUpload, setShowUpload] = useState(false);
  const [clientError, setClientError] = useState<Error | null>(null);
  const [previewTarget, setPreviewTarget] = useState<DownloadUrl | null>(null);

  const canCreate = can(me.data, companyId, 'DOCUMENTS:CREATE');
  const canDelete = can(me.data, companyId, 'DOCUMENTS:DELETE');
  const types = useDocumentTypes(companyId, false);
  const docs = useEmployeeDocuments(employeeId, filterTypeId);
  const upload = useUploadEmployeeDocument(employeeId);
  const remove = useDeleteEmployeeDocument();

  const handleUpload = (values: UploadFormValues, file: File): void => {
    void upload
      .mutateAsync({
        docTypeId: values.docTypeId,
        file,
        issuedDate: values.issuedDate?.format('YYYY-MM-DD'),
        expiresAt: values.expiresAt?.format('YYYY-MM-DD'),
        note: values.note,
      })
      .then(() => {
        notify.success('document.done.uploaded');
        setShowUpload(false);
      });
  };

  return {
    filterTypeId,
    setFilterTypeId,
    showUpload,
    setShowUpload,
    setClientError,
    previewTarget,
    setPreviewTarget,
    canCreate,
    canDelete,
    types,
    docs,
    upload,
    handleOpen: (row: EmployeeDocument, asPreview: boolean) => {
      openDocumentTarget(row, asPreview, setPreviewTarget, setClientError);
    },
    handleUpload,
    handleDelete: (id: string) => {
      void remove.mutateAsync(id).then(() => {
        notify.success('document.done.deleted');
      });
    },
    error: clientError ?? docs.error ?? types.error ?? upload.error ?? remove.error,
  };
}

function DocumentsToolbar(props: {
  types: { id: string; name: string }[];
  filterTypeId: string | undefined;
  canCreate: boolean;
  onFilter: (val: string | undefined) => void;
  onToggleUpload: () => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
      <Select
        allowClear
        className="min-w-56"
        placeholder={t('document.list.filterType')}
        value={props.filterTypeId}
        onChange={props.onFilter}
        options={props.types.map((dt) => ({ label: dt.name, value: dt.id }))}
      />
      {props.canCreate && (
        <Button type="primary" icon={<UploadOutlined />} onClick={props.onToggleUpload}>
          {t('document.list.upload')}
        </Button>
      )}
    </div>
  );
}

export function EmployeeDocumentsTab({ employeeId, companyId }: Props): ReactElement {
  const { t } = useTranslation();
  const ctrl = useEmployeeDocsController(employeeId, companyId);
  const columns = buildDocumentColumns({
    t,
    canDelete: ctrl.canDelete,
    onOpen: ctrl.handleOpen,
    onDelete: ctrl.handleDelete,
  });

  return (
    <div>
      <ErrorAlert error={ctrl.error} />
      <DocumentsToolbar
        types={ctrl.types.data ?? []}
        filterTypeId={ctrl.filterTypeId}
        canCreate={ctrl.canCreate}
        onFilter={(val) => {
          ctrl.setFilterTypeId(val);
        }}
        onToggleUpload={() => {
          ctrl.setShowUpload((p) => !p);
        }}
      />
      {ctrl.showUpload && ctrl.canCreate && (
        <UploadDocumentForm
          types={ctrl.types.data ?? []}
          loading={ctrl.upload.isPending}
          onClientError={ctrl.setClientError}
          onSubmit={ctrl.handleUpload}
          onCancel={() => {
            ctrl.setShowUpload(false);
          }}
        />
      )}
      {ctrl.docs.isLoading ? (
        <Skeleton active />
      ) : (
        <Table
          rowKey="id"
          dataSource={ctrl.docs.data ?? []}
          columns={columns}
          pagination={false}
          locale={{ emptyText: <Empty description={t('document.list.empty')} /> }}
        />
      )}
      <PreviewModal
        target={ctrl.previewTarget}
        onClose={() => {
          ctrl.setPreviewTarget(null);
        }}
      />
    </div>
  );
}
