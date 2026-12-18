import { Alert, Empty, Skeleton, Table } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import type { ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import type { FolderTree, LibraryDocument } from '../api/useLibrary';
import { ErrorAlert } from '../components/ErrorAlert';
import { FolderTreePanel } from '../components/library/FolderTreePanel';
import { LibraryModals } from '../components/library/LibraryModals';
import { LibraryToolbar } from '../components/library/LibraryToolbar';
import { useLibraryPageState } from '../components/library/useLibraryPageState';

function emptyTableText(
  t: TFunction,
  showTrash: boolean,
  activeFolderId: string | undefined,
  hasSearch: boolean,
): string {
  if (showTrash) {
    return t('document.library.emptyTrash');
  }
  if (activeFolderId || hasSearch) {
    return t('document.library.emptyDocs');
  }
  return t('document.library.selectFolderHint');
}

function LibraryContent(props: {
  showTrash: boolean;
  treeLoading: boolean;
  folders: FolderTree[];
  activeFolderId: string | undefined;
  docsLoading: boolean;
  rows: LibraryDocument[];
  columns: ColumnsType<LibraryDocument>;
  hasSearch: boolean;
  onSelectFolder: (id: string) => void;
  onRenameFolder: (f: FolderTree) => void;
  onDeleteFolder: (f: FolderTree) => void;
}): ReactElement {
  const { t } = useTranslation();
  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
      {!props.showTrash && (
        <FolderTreePanel
          loading={props.treeLoading}
          folders={props.folders}
          activeFolderId={props.activeFolderId}
          onSelect={props.onSelectFolder}
          onRename={props.onRenameFolder}
          onDelete={props.onDeleteFolder}
        />
      )}
      <div className={props.showTrash ? 'lg:col-span-12' : 'lg:col-span-8'}>
        {props.docsLoading ? (
          <Skeleton active />
        ) : (
          <Table
            rowKey="id"
            dataSource={props.rows}
            columns={props.columns}
            pagination={false}
            locale={{
              emptyText: (
                <Empty
                  description={emptyTableText(
                    t,
                    props.showTrash,
                    props.activeFolderId,
                    props.hasSearch,
                  )}
                />
              ),
            }}
          />
        )}
      </div>
    </div>
  );
}

export function DocumentLibraryPage(): ReactElement {
  const s = useLibraryPageState();
  const { data, act } = s;

  return (
    <div>
      <ErrorAlert error={act.mutationError ?? data.queryError} />
      <LibraryToolbar
        search={s.search}
        showTrash={s.showTrash}
        canCreateFolder={data.canCreateRoot || data.canManageHere}
        canManageFolder={data.canManageHere && Boolean(data.selectedFolder)}
        canUploadHere={data.canUploadHere && Boolean(data.selectedFolder)}
        uploading={act.uploading}
        onSearch={s.setSearch}
        onNewFolder={() => {
          s.setEditingFolder(null);
          s.setFolderModalOpen(true);
        }}
        onPermissions={() => {
          s.setPermFolder(data.selectedFolder ?? null);
        }}
        onFileChange={act.handleFileChange}
        onToggleTrash={() => {
          s.setShowTrash((prev) => !prev);
        }}
      />
      {s.showTrash && (
        <Alert type="info" showIcon className="mb-4" title={act.t('document.library.trashHint')} />
      )}
      <LibraryContent
        showTrash={s.showTrash}
        treeLoading={data.treeLoading}
        folders={data.folders}
        activeFolderId={data.activeFolderId}
        docsLoading={data.docsLoading}
        rows={data.rows}
        columns={s.columns}
        hasSearch={data.hasSearch}
        onSelectFolder={s.setSelectedFolderId}
        onRenameFolder={(f) => {
          s.setEditingFolder(f);
          s.setFolderModalOpen(true);
        }}
        onDeleteFolder={act.handleDeleteFolder}
      />
      <LibraryModals {...s.modalProps} />
    </div>
  );
}
