package vn.hrmpig.document.internal.service;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.document.internal.entity.DocumentFolder;
import vn.hrmpig.document.internal.repository.DocumentFolderRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;

/** Validates folder naming uniqueness and tree hierarchy invariants (BR-24). */
@Component
class FolderTreeValidator {

  private final DocumentFolderRepository folders;

  FolderTreeValidator(DocumentFolderRepository folders) {
    this.folders = folders;
  }

  boolean canManageRoot(CallerAccess caller, UUID companyId) {
    return caller.systemAdmin() || caller.can(companyId, Feature.DOCUMENTS, Action.CREATE);
  }

  void ensureUniqueName(UUID companyId, UUID parentId, String name, UUID excludeFolderId) {
    boolean exists;
    if (excludeFolderId == null) {
      exists =
          parentId == null
              ? folders.existsByCompanyIdAndParentIdIsNullAndNameIgnoreCase(companyId, name)
              : folders.existsByCompanyIdAndParentIdAndNameIgnoreCase(companyId, parentId, name);
    } else {
      exists =
          parentId == null
              ? folders.existsByCompanyIdAndParentIdIsNullAndNameIgnoreCaseAndIdNot(
                  companyId, name, excludeFolderId)
              : folders.existsByCompanyIdAndParentIdAndNameIgnoreCaseAndIdNot(
                  companyId, parentId, name, excludeFolderId);
    }
    if (exists) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_EXISTS, "Folder name already exists in parent");
    }
  }

  void validateMoveToRoot(CallerAccess caller, DocumentFolder folder) {
    if (folder.getParentId() != null && !canManageRoot(caller, folder.getCompanyId())) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_FORBIDDEN, "Missing permission to move folder to root");
    }
  }

  void validateMoveToParent(DocumentFolder folder, DocumentFolder parent) {
    if (Objects.equals(folder.getId(), parent.getId())) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_CYCLE, "Folder cannot be its own parent");
    }
    if (!folder.getCompanyId().equals(parent.getCompanyId())) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Target parent not found");
    }
    Map<UUID, DocumentFolder> byId =
        FolderAccessResolver.indexById(
            folders.findByCompanyIdOrderByNameAsc(folder.getCompanyId()));
    if (FolderAccessResolver.createsCycle(folder.getId(), parent.getId(), byId)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_CYCLE, "Cannot move folder under its own descendant");
    }
  }
}
