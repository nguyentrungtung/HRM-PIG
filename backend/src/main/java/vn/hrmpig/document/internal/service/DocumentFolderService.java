package vn.hrmpig.document.internal.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.document.internal.dto.FolderRequest;
import vn.hrmpig.document.internal.dto.FolderTreeResponse;
import vn.hrmpig.document.internal.entity.DocumentFolder;
import vn.hrmpig.document.internal.entity.DocumentFolderAcl;
import vn.hrmpig.document.internal.entity.FolderPermission;
import vn.hrmpig.document.internal.repository.DocumentFolderAclRepository;
import vn.hrmpig.document.internal.repository.DocumentFolderRepository;
import vn.hrmpig.document.internal.repository.LibraryDocumentRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Manages company document library folders and their ACLs (US-26, BR-24). */
@Service
public class DocumentFolderService {

  private final DocumentFolderRepository folders;
  private final DocumentFolderAclRepository acls;
  private final LibraryDocumentRepository libraryDocuments;
  private final FolderAccessResolver resolver;
  private final CurrentAccess currentAccess;
  private final OrganizationFacade orgs;

  DocumentFolderService(
      DocumentFolderRepository folders,
      DocumentFolderAclRepository acls,
      LibraryDocumentRepository libraryDocuments,
      FolderAccessResolver resolver,
      CurrentAccess currentAccess,
      OrganizationFacade orgs) {
    this.folders = folders;
    this.acls = acls;
    this.libraryDocuments = libraryDocuments;
    this.resolver = resolver;
    this.currentAccess = currentAccess;
    this.orgs = orgs;
  }

  /** Returns the folder tree visible to the caller inside {@code companyId}. */
  @Transactional(readOnly = true)
  public List<FolderTreeResponse> tree(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Company not visible");
    }
    List<DocumentFolder> all = folders.findByCompanyIdOrderByNameAsc(companyId);
    if (all.isEmpty()) {
      return List.of();
    }
    Map<UUID, DocumentFolder> byId = FolderAccessResolver.indexById(all);
    Map<UUID, List<DocumentFolderAcl>> aclMap =
        FolderAccessResolver.groupAcls(acls.findByFolderIdIn(byId.keySet()));
    CallerAccess caller = requireCaller();
    FolderAccessResolver.CallerPrincipals principals = resolver.principals(caller, companyId);

    Map<UUID, FolderPermission> effectiveMap = new LinkedHashMap<>();
    for (DocumentFolder f : all) {
      resolver
          .resolve(f.getId(), principals, byId, aclMap)
          .ifPresent(perm -> effectiveMap.put(f.getId(), perm));
    }
    return FolderAccessResolver.buildTree(null, all, effectiveMap);
  }

  /**
   * Creates a folder; root creation requires company {@code DOCUMENTS:CREATE/UPDATE}, child
   * requires {@code MANAGE}.
   */
  @Transactional
  public FolderTreeResponse create(FolderRequest req) {
    CallerAccess caller = requireCaller();
    UUID companyId = resolveCompanyId(req);
    String name = req.name().trim();
    DocumentFolder parent = null;
    if (req.parentId() != null) {
      parent = requireFolder(req.parentId());
      if (!companyId.equals(parent.getCompanyId())) {
        throw new BusinessException(
            DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Parent folder not found");
      }
      requirePermission(caller, parent, FolderPermission.MANAGE);
    } else if (!caller.systemAdmin() && !caller.can(companyId, Feature.DOCUMENTS, Action.CREATE)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_FORBIDDEN, "Missing permission to create root folder");
    }

    ensureUniqueName(companyId, req.parentId(), name, null);
    DocumentFolder saved =
        folders.save(new DocumentFolder(orgs.groupId(), companyId, req.parentId(), name, true));
    FolderPermission perm = effectivePermission(caller, saved).orElse(FolderPermission.MANAGE);
    return toFlatNode(saved, perm);
  }

  /** Renames or moves a folder; requires {@code MANAGE} on the folder and target parent. */
  @Transactional
  public FolderTreeResponse update(UUID folderId, FolderRequest req) {
    CallerAccess caller = requireCaller();
    DocumentFolder folder = requireFolder(folderId);
    requirePermission(caller, folder, FolderPermission.MANAGE);

    UUID newParentId = req.parentId();
    if (Objects.equals(folderId, newParentId)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_CYCLE, "Folder cannot be its own parent");
    }
    if (newParentId != null) {
      DocumentFolder parent = requireFolder(newParentId);
      if (!folder.getCompanyId().equals(parent.getCompanyId())) {
        throw new BusinessException(
            DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Target parent not found");
      }
      requirePermission(caller, parent, FolderPermission.MANAGE);
      ensureNoCycle(folderId, newParentId, folder.getCompanyId());
    }

    String name = req.name().trim();
    ensureUniqueName(folder.getCompanyId(), newParentId, name, folderId);
    folder.renameAndMove(name, newParentId);
    DocumentFolder saved = folders.save(folder);
    FolderPermission perm = effectivePermission(caller, saved).orElse(FolderPermission.MANAGE);
    return toFlatNode(saved, perm);
  }

  /** Deletes an empty folder; requires {@code MANAGE}. */
  @Transactional
  public void delete(UUID folderId) {
    CallerAccess caller = requireCaller();
    DocumentFolder folder = requireFolder(folderId);
    requirePermission(caller, folder, FolderPermission.MANAGE);
    if (folders.existsByParentId(folderId) || libraryDocuments.existsByFolderId(folderId)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_NOT_EMPTY, "Folder still contains subfolders or documents");
    }
    acls.deleteByFolderId(folderId);
    folders.delete(folder);
  }

  /** Checks that the caller holds at least {@code required} on {@code folderId}. */
  public DocumentFolder requireFolderWithPermission(UUID folderId, FolderPermission required) {
    CallerAccess caller = requireCaller();
    DocumentFolder folder = requireFolder(folderId);
    requirePermission(caller, folder, required);
    return folder;
  }

  private void requirePermission(
      CallerAccess caller, DocumentFolder folder, FolderPermission required) {
    FolderPermission held = effectivePermission(caller, folder).orElse(null);
    if (held == null || !held.includes(required)) {
      throw new BusinessException(DocumentErrorCode.DOC_FOLDER_FORBIDDEN, "Không có quyền");
    }
  }

  private Optional<FolderPermission> effectivePermission(
      CallerAccess caller, DocumentFolder folder) {
    List<DocumentFolder> all = folders.findByCompanyIdOrderByNameAsc(folder.getCompanyId());
    Map<UUID, DocumentFolder> byId = FolderAccessResolver.indexById(all);
    Map<UUID, List<DocumentFolderAcl>> aclMap =
        FolderAccessResolver.groupAcls(acls.findByFolderIdIn(byId.keySet()));
    FolderAccessResolver.CallerPrincipals principals =
        resolver.principals(caller, folder.getCompanyId());
    return resolver.resolve(folder.getId(), principals, byId, aclMap);
  }

  private CallerAccess requireCaller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new AccessDeniedException("Authentication required"));
  }

  private DocumentFolder requireFolder(UUID folderId) {
    return folders
        .findById(folderId)
        .orElseThrow(() ->
            new BusinessException(DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Folder not found"));
  }

  private UUID resolveCompanyId(FolderRequest req) {
    if (req.companyId() != null) {
      if (!orgs.companyVisible(req.companyId())) {
        throw new BusinessException(DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Company not visible");
      }
      return req.companyId();
    }
    if (req.parentId() != null) {
      return requireFolder(req.parentId()).getCompanyId();
    }
    throw new BusinessException(DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Company id required");
  }

  private void ensureUniqueName(UUID companyId, UUID parentId, String name, UUID excludeFolderId) {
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

  private void ensureNoCycle(UUID folderId, UUID targetParentId, UUID companyId) {
    Map<UUID, DocumentFolder> byId =
        FolderAccessResolver.indexById(folders.findByCompanyIdOrderByNameAsc(companyId));
    UUID cursor = targetParentId;
    int guard = 0;
    while (cursor != null && guard++ <= byId.size() + 1) {
      if (folderId.equals(cursor)) {
        throw new BusinessException(
            DocumentErrorCode.DOC_FOLDER_CYCLE, "Cannot move folder under its own descendant");
      }
      DocumentFolder f = byId.get(cursor);
      cursor = f == null ? null : f.getParentId();
    }
  }

  private FolderTreeResponse toFlatNode(DocumentFolder f, FolderPermission perm) {
    return new FolderTreeResponse(
        f.getId(),
        f.getCompanyId(),
        f.getParentId(),
        f.getName(),
        f.isInheritParent(),
        perm,
        List.of());
  }
}
