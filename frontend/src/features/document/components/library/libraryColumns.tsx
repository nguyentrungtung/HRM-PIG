import {
  DeleteOutlined,
  DownloadOutlined,
  EyeOutlined,
  HistoryOutlined,
  RollbackOutlined,
} from '@ant-design/icons';
import { Button, Space, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import type { LibraryDocument } from '../../api/useLibrary';

export interface ActionCtx {
  t: TFunction;
  showTrash: boolean;
  canManageHere: boolean;
  onOpen: (row: LibraryDocument, preview: boolean) => void;
  onVersions: (row: LibraryDocument) => void;
  onTrash: (row: LibraryDocument) => void;
  onRestoreTrash: (row: LibraryDocument) => void;
  onPurge: (row: LibraryDocument) => void;
}

function renderTrashActions(row: LibraryDocument, ctx: ActionCtx): ReactElement {
  return (
    <Space>
      <Button
        size="small"
        icon={<RollbackOutlined />}
        onClick={() => {
          ctx.onRestoreTrash(row);
        }}
      >
        {ctx.t('document.library.restoreTrash')}
      </Button>
      <Button
        size="small"
        danger
        icon={<DeleteOutlined />}
        onClick={() => {
          ctx.onPurge(row);
        }}
      >
        {ctx.t('document.library.purgePermanent')}
      </Button>
    </Space>
  );
}

function renderDocActions(row: LibraryDocument, ctx: ActionCtx): ReactElement {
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
      <Button
        size="small"
        icon={<HistoryOutlined />}
        onClick={() => {
          ctx.onVersions(row);
        }}
      >
        {ctx.t('document.library.versions')}
      </Button>
      {ctx.canManageHere && (
        <Button
          size="small"
          danger
          icon={<DeleteOutlined />}
          onClick={() => {
            ctx.onTrash(row);
          }}
        >
          {ctx.t('document.library.moveToTrash')}
        </Button>
      )}
    </Space>
  );
}

export function buildLibraryColumns(
  ctx: ActionCtx,
  hasSearch: boolean,
): ColumnsType<LibraryDocument> {
  return [
    { title: ctx.t('document.columns.file'), dataIndex: 'name', key: 'name' },
    ...(ctx.showTrash || hasSearch
      ? [{ title: ctx.t('document.library.folderCol'), dataIndex: 'folderName', key: 'folderName' }]
      : []),
    {
      title: ctx.t('document.library.versionCol'),
      dataIndex: 'currentVersion',
      key: 'currentVersion',
      render: (v: number) => <Tag color="blue">v{v}</Tag>,
    },
    ...(ctx.showTrash
      ? [
          {
            title: ctx.t('document.library.deletedAt'),
            dataIndex: 'deletedAt',
            key: 'deletedAt',
            render: (v: string | null | undefined) => (v ? v.slice(0, 16).replace('T', ' ') : '—'),
          },
        ]
      : []),
    {
      key: 'actions',
      render: (_, row) =>
        ctx.showTrash ? renderTrashActions(row, ctx) : renderDocActions(row, ctx),
    },
  ];
}
