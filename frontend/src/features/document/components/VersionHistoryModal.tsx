import { DownloadOutlined, EyeOutlined, RollbackOutlined } from '@ant-design/icons';
import { Button, Modal, Space, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import type { DownloadUrl } from '../api/useDocuments';
import {
  fetchLibraryDownloadUrl,
  type LibraryVersion,
  useDocumentVersions,
  useRestoreLibraryVersion,
} from '../api/useLibrary';
import { ErrorAlert } from './ErrorAlert';

interface Props {
  documentId: string | undefined;
  documentName: string;
  canUpload: boolean;
  onPreview: (target: DownloadUrl) => void;
  onClose: () => void;
}

interface VersionColOpts {
  t: TFunction;
  canUpload: boolean;
  restoring: boolean;
  onOpen: (ver: LibraryVersion, preview: boolean) => void;
  onRestore: (ver: LibraryVersion) => void;
}

function renderVersionActions(
  row: LibraryVersion,
  idx: number,
  opts: VersionColOpts,
): ReactElement {
  return (
    <Space>
      {row.previewable && (
        <Button
          size="small"
          icon={<EyeOutlined />}
          onClick={() => {
            opts.onOpen(row, true);
          }}
        >
          {opts.t('document.list.preview')}
        </Button>
      )}
      <Button
        size="small"
        icon={<DownloadOutlined />}
        onClick={() => {
          opts.onOpen(row, false);
        }}
      >
        {opts.t('document.list.download')}
      </Button>
      {opts.canUpload && idx > 0 && (
        <Button
          size="small"
          icon={<RollbackOutlined />}
          loading={opts.restoring}
          onClick={() => {
            opts.onRestore(row);
          }}
        >
          {opts.t('document.library.restoreVersion')}
        </Button>
      )}
    </Space>
  );
}

function buildVersionColumns(opts: VersionColOpts): ColumnsType<LibraryVersion> {
  return [
    {
      title: opts.t('document.library.versionCol'),
      dataIndex: 'versionNumber',
      key: 'versionNumber',
      render: (num: number, _, idx) => <Tag color={idx === 0 ? 'blue' : 'default'}>v{num}</Tag>,
    },
    { title: opts.t('document.columns.file'), dataIndex: 'originalName', key: 'originalName' },
    {
      title: opts.t('document.columns.uploadedAt'),
      dataIndex: 'uploadedAt',
      key: 'uploadedAt',
      render: (v: string) => v.slice(0, 16).replace('T', ' '),
    },
    { key: 'actions', render: (_, row, idx) => renderVersionActions(row, idx, opts) },
  ];
}

function openLibraryVersion(
  ver: LibraryVersion,
  preview: boolean,
  onPreview: (target: DownloadUrl) => void,
  onError: (err: Error) => void,
): void {
  void fetchLibraryDownloadUrl(ver.documentId, ver.versionNumber)
    .then((target) => {
      if (preview && target.previewable) {
        onPreview(target);
      } else {
        window.open(target.url, '_blank', 'noopener,noreferrer');
      }
    })
    .catch((err: unknown) => {
      onError(err instanceof Error ? err : new Error('Failed'));
    });
}

export function VersionHistoryModal({
  documentId,
  documentName,
  canUpload,
  onPreview,
  onClose,
}: Props): ReactElement {
  const { t } = useTranslation();
  const confirm = useConfirm();
  const notify = useNotify();
  const versions = useDocumentVersions(documentId);
  const restore = useRestoreLibraryVersion();
  const [openError, setOpenError] = useState<Error | null>(null);

  const columns = buildVersionColumns({
    t,
    canUpload,
    restoring: restore.isPending,
    onOpen: (ver, preview) => {
      setOpenError(null);
      openLibraryVersion(ver, preview, onPreview, setOpenError);
    },
    onRestore: (row) => {
      confirm({
        title: t('document.library.restoreVersionConfirm', { version: row.versionNumber }),
        description: documentName,
        confirmText: t('document.library.restoreVersion'),
        tone: 'primary',
        onConfirm: async () => {
          await restore.mutateAsync({
            documentId: row.documentId,
            versionNumber: row.versionNumber,
          });
          notify.success('document.library.done.versionRestored');
        },
      });
    },
  });

  return (
    <Modal
      open={Boolean(documentId)}
      title={`${t('document.library.versions')} — ${documentName}`}
      footer={null}
      width={760}
      onCancel={onClose}
      destroyOnHidden
    >
      <ErrorAlert error={versions.error ?? restore.error ?? openError} />
      <Table
        rowKey="id"
        loading={versions.isLoading}
        dataSource={versions.data ?? []}
        columns={columns}
        pagination={false}
      />
    </Modal>
  );
}
