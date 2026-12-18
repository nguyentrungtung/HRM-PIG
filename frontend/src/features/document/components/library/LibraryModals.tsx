import type { ReactElement } from 'react';
import type { DownloadUrl } from '../../api/useDocuments';
import type { FolderTree, LibraryDocument } from '../../api/useLibrary';
import { FolderModal } from '../FolderModal';
import { FolderPermissionsModal } from '../FolderPermissionsModal';
import { PreviewModal } from '../PreviewModal';
import { VersionHistoryModal } from '../VersionHistoryModal';

export interface LibraryModalsProps {
  companyId: string | undefined;
  folders: FolderTree[];
  defaultParentId: string | undefined;
  folderModalOpen: boolean;
  editingFolder: FolderTree | null;
  permFolder: FolderTree | null;
  versionDoc: LibraryDocument | null;
  canUploadHere: boolean;
  previewTarget: DownloadUrl | null;
  onCloseFolder: () => void;
  onClosePerm: () => void;
  onCloseVersion: () => void;
  onPreview: (target: DownloadUrl | null) => void;
  onNotify: (key: string) => void;
}

export function LibraryModals(props: LibraryModalsProps): ReactElement {
  return (
    <>
      <FolderModal
        open={props.folderModalOpen}
        companyId={props.companyId}
        editing={props.editingFolder}
        defaultParentId={props.defaultParentId}
        folders={props.folders}
        onClose={props.onCloseFolder}
        onSaved={() => {
          props.onNotify('document.library.done.folderSaved');
        }}
      />
      <FolderPermissionsModal
        folderId={props.permFolder?.id}
        folderName={props.permFolder?.name ?? ''}
        companyId={props.companyId}
        onClose={props.onClosePerm}
        onSaved={() => {
          props.onNotify('document.library.done.permissionsSaved');
        }}
      />
      <VersionHistoryModal
        documentId={props.versionDoc?.id}
        documentName={props.versionDoc?.name ?? ''}
        canUpload={props.canUploadHere}
        onPreview={props.onPreview}
        onClose={props.onCloseVersion}
      />
      <PreviewModal
        target={props.previewTarget}
        onClose={() => {
          props.onPreview(null);
        }}
      />
    </>
  );
}
