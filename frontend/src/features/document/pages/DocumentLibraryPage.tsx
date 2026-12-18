import { Alert, Empty, Skeleton, Table } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import type { TFunction } from 'i18next';
import { useState, type ChangeEvent, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '../../../shared/api/client';
import { useConfirm } from '../../../shared/ui/useConfirm';
import { useNotify } from '../../../shared/ui/useNotify';
import { can, useMe } from '../../identity';
import { useWorkingCompany } from '../../workspace';
import { MAX_DOCUMENT_BYTES, type DownloadUrl } from '../api/useDocuments';
import {
  fetchLibraryDownloadUrl,
  type FolderTree,
  type LibraryDocument,
  useDeleteFolder,
  useFolderDocuments,
  useFolderTree,
  useLibraryTrash,
  useSearchLibrary,
  useTrashAction,
  useUploadLibraryDocument,
} from '../api/useLibrary';
import { ErrorAlert } from '../components/ErrorAlert';
import { FolderTreePanel } from '../components/library/FolderTreePanel';
import { LibraryModals } from '../components/library/LibraryModals';
import { LibraryToolbar } from '../components/library/LibraryToolbar';
import { buildLibraryColumns, type ActionCtx } from '../components/library/libraryColumns';

function findFolder(nodes: FolderTree[], id: string | undefined): FolderTree | undefined {
  if (!id) {
    return undefined;
  }
  for (const n of nodes) {
    if (n.id === id) {
      return n;
    }
    const found = findFolder(n.children, id);
    if (found) {
      return found;
    }
  }
  return undefined;
}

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

function pickDocState(
  showTrash: boolean,
  hasSearch: boolean,
  trash: { data?: LibraryDocument[]; isLoading: boolean; error: Error | null },
  search: { data?: LibraryDocument[]; isLoading: boolean; error: Error | null },
) {
  return showTrash ? trash : hasSearch ? search : null;
}

function folderRights(selectedFolder: FolderTree | undefined) {
  const perm = selectedFolder?.effectivePermission;
  return {
    canUploadHere: perm === 'UPLOAD' || perm === 'MANAGE',
    canManageHere: perm === 'MANAGE',
  };
}

function useLibraryData(
  companyId: string | undefined,
  selectedFolderId: string | undefined,
  search: string,
  showTrash: boolean,
) {
  const me = useMe();
  const treeQuery = useFolderTree(companyId);
  const folders = treeQuery.data ?? [];
  const selectedFolder = findFolder(folders, selectedFolderId) ?? folders[0];
  const activeFolderId = selectedFolder?.id;
  const hasSearch = search.trim().length > 0;
  const folderDocs = useFolderDocuments(showTrash || hasSearch ? undefined : activeFolderId, '');
  const searchDocs = useSearchLibrary(companyId, search, !showTrash);
  const trashDocs = useLibraryTrash(companyId, showTrash);
  const active = pickDocState(showTrash, hasSearch, trashDocs, searchDocs) ?? folderDocs;

  return {
    folders,
    selectedFolder,
    activeFolderId,
    hasSearch,
    canCreateRoot: can(me.data, companyId, 'DOCUMENTS:CREATE'),
    ...folderRights(selectedFolder),
    treeLoading: treeQuery.isLoading,
    rows: active.data ?? [],
    docsLoading: active.isLoading,
    queryError: treeQuery.error ?? active.error,
  };
}

function openLibraryTarget(
  row: LibraryDocument,
  preview: boolean,
  onPreview: (t: DownloadUrl) => void,
  onError: (err: Error) => void,
): void {
  void fetchLibraryDownloadUrl(row.id)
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

function useLibraryActions(
  companyId: string | undefined,
  activeFolderId: string | undefined,
  setSelectedFolderId: (id: string | undefined) => void,
) {
  const { t } = useTranslation();
  const notify = useNotify();
  const confirm = useConfirm();
  const deleteFolder = useDeleteFolder(companyId);
  const upload = useUploadLibraryDocument();
  const trashAction = useTrashAction();
  const [previewTarget, setPreviewTarget] = useState<DownloadUrl | null>(null);
  const [clientError, setClientError] = useState<Error | null>(null);

  return {
    t,
    notify,
    confirm,
    previewTarget,
    setPreviewTarget,
    uploading: upload.isPending,
    mutationError: clientError ?? deleteFolder.error ?? upload.error ?? trashAction.error,
    openDocument: (row: LibraryDocument, preview: boolean) => {
      setClientError(null);
      openLibraryTarget(row, preview, setPreviewTarget, setClientError);
    },
    handleFileChange: (e: ChangeEvent<HTMLInputElement>) => {
      const file = e.target.files?.[0];
      e.target.value = '';
      if (!file || !activeFolderId) {
        return;
      }
      setClientError(null);
      if (file.size > MAX_DOCUMENT_BYTES) {
        setClientError(new ApiError(400, 'DOC_FILE_TOO_LARGE'));
        return;
      }
      void upload
        .mutateAsync({ folderId: activeFolderId, file })
        .then(() => {
          notify.success('document.library.done.uploaded');
        })
        .catch(() => undefined);
    },
    handleDeleteFolder: (f: FolderTree) => {
      confirm({
        title: t('document.library.deleteFolderConfirm', { name: f.name }),
        description: t('document.library.foldersTitle'),
        confirmText: t('common.delete'),
        onConfirm: async () => {
          await deleteFolder.mutateAsync(f.id);
          if (activeFolderId === f.id) {
            setSelectedFolderId(undefined);
          }
          notify.success('document.library.done.folderDeleted');
        },
      });
    },
    trashAction,
  };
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

function buildTrashHandlers(
  act: ReturnType<typeof useLibraryActions>,
): Pick<ActionCtx, 'onTrash' | 'onRestoreTrash' | 'onPurge'> {
  return {
    onTrash: (row) => {
      act.confirm({
        title: act.t('document.library.moveToTrashConfirm', { name: row.name }),
        description: act.t('document.library.title'),
        confirmText: act.t('document.library.moveToTrash'),
        onConfirm: async () => {
          await act.trashAction.mutateAsync({ action: 'trash', documentId: row.id });
          act.notify.success('document.library.done.trashed');
        },
      });
    },
    onRestoreTrash: (row) => {
      void act.trashAction
        .mutateAsync({ action: 'restore', documentId: row.id })
        .then(() => {
          act.notify.success('document.library.done.restored');
        })
        .catch(() => undefined);
    },
    onPurge: (row) => {
      act.confirm({
        title: act.t('document.library.purgePermanentConfirm', { name: row.name }),
        description: act.t('document.library.trash'),
        confirmText: act.t('document.library.purgePermanent'),
        onConfirm: async () => {
          await act.trashAction.mutateAsync({ action: 'purge', documentId: row.id });
          act.notify.success('document.library.done.purged');
        },
      });
    },
  };
}

function useLibraryPageState() {
  const { companyId } = useWorkingCompany();
  const [selectedFolderId, setSelectedFolderId] = useState<string | undefined>(undefined);
  const [search, setSearch] = useState('');
  const [showTrash, setShowTrash] = useState(false);
  const [folderModalOpen, setFolderModalOpen] = useState(false);
  const [editingFolder, setEditingFolder] = useState<FolderTree | null>(null);
  const [permFolder, setPermFolder] = useState<FolderTree | null>(null);
  const [versionDoc, setVersionDoc] = useState<LibraryDocument | null>(null);

  const data = useLibraryData(companyId, selectedFolderId, search, showTrash);
  const act = useLibraryActions(companyId, data.activeFolderId, setSelectedFolderId);
  const columns = buildLibraryColumns(
    {
      t: act.t,
      showTrash,
      canManageHere: data.canManageHere,
      onOpen: act.openDocument,
      onVersions: setVersionDoc,
      ...buildTrashHandlers(act),
    },
    data.hasSearch,
  );
  return {
    setSelectedFolderId,
    search,
    setSearch,
    showTrash,
    setShowTrash,
    setFolderModalOpen,
    setEditingFolder,
    setPermFolder,
    data,
    act,
    columns,
    modalProps: {
      companyId,
      folders: data.folders,
      defaultParentId: data.canManageHere ? data.activeFolderId : undefined,
      folderModalOpen,
      editingFolder,
      permFolder,
      versionDoc,
      canUploadHere: data.canUploadHere,
      previewTarget: act.previewTarget,
      onCloseFolder: () => {
        setFolderModalOpen(false);
      },
      onClosePerm: () => {
        setPermFolder(null);
      },
      onCloseVersion: () => {
        setVersionDoc(null);
      },
      onPreview: act.setPreviewTarget,
      onNotify: act.notify.success,
    },
  };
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
