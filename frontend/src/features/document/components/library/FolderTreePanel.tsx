import { DeleteOutlined, EditOutlined } from '@ant-design/icons';
import { Card, Empty, Skeleton, Tag, Tree, type TreeDataNode } from 'antd';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { IconButton } from '../../../../shared/ui/IconButton';
import type { FolderTree } from '../../api/useLibrary';

function toTreeData(
  nodes: FolderTree[],
  t: TFunction,
  onRename: (f: FolderTree) => void,
  onDelete: (f: FolderTree) => void,
): TreeDataNode[] {
  return nodes.map((f) => ({
    key: f.id,
    title: (
      <span className="inline-flex items-center gap-1">
        <span>{f.name}</span>
        <Tag className="ml-1">{t(`document.library.permLevels.${f.effectivePermission}`)}</Tag>
        {f.effectivePermission === 'MANAGE' && (
          <span
            onClick={(e) => {
              e.stopPropagation();
            }}
          >
            <IconButton
              label={t('document.library.renameFolder')}
              icon={<EditOutlined />}
              onClick={() => {
                onRename(f);
              }}
            />
            <IconButton
              label={t('document.library.deleteFolder')}
              icon={<DeleteOutlined />}
              onClick={() => {
                onDelete(f);
              }}
            />
          </span>
        )}
      </span>
    ),
    children: toTreeData(f.children, t, onRename, onDelete),
  }));
}

export interface FolderTreePanelProps {
  loading: boolean;
  folders: FolderTree[];
  activeFolderId: string | undefined;
  onSelect: (id: string) => void;
  onRename: (f: FolderTree) => void;
  onDelete: (f: FolderTree) => void;
}

export function FolderTreePanel(props: FolderTreePanelProps): ReactElement {
  const { t } = useTranslation();
  return (
    <Card size="small" title={t('document.library.foldersTitle')} className="lg:col-span-4">
      {props.loading ? (
        <Skeleton active />
      ) : props.folders.length === 0 ? (
        <Empty description={t('document.library.emptyFolders')} />
      ) : (
        <Tree
          defaultExpandAll
          selectedKeys={props.activeFolderId ? [props.activeFolderId] : []}
          treeData={toTreeData(props.folders, t, props.onRename, props.onDelete)}
          onSelect={(keys) => {
            const first = keys[0];
            if (typeof first === 'string') {
              props.onSelect(first);
            }
          }}
        />
      )}
    </Card>
  );
}
