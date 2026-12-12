package vn.hrmpig.document.internal.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.document.internal.dto.FolderAclDto;
import vn.hrmpig.document.internal.dto.FolderPermissionsRequest;
import vn.hrmpig.document.internal.dto.FolderPermissionsResponse;
import vn.hrmpig.document.internal.entity.DocumentFolder;
import vn.hrmpig.document.internal.entity.DocumentFolderAcl;
import vn.hrmpig.document.internal.entity.FolderAclTargetType;
import vn.hrmpig.document.internal.entity.FolderPermission;
import vn.hrmpig.document.internal.repository.DocumentFolderAclRepository;
import vn.hrmpig.document.internal.repository.DocumentFolderRepository;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Manages ACL entries on company document folders (US-26, BR-24). */
@Service
public class FolderAclService {

  private final DocumentFolderRepository folders;
  private final DocumentFolderAclRepository acls;
  private final DocumentFolderService folderService;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;

  FolderAclService(
      DocumentFolderRepository folders,
      DocumentFolderAclRepository acls,
      DocumentFolderService folderService,
      IdentityFacade identity,
      OrganizationFacade orgs) {
    this.folders = folders;
    this.acls = acls;
    this.folderService = folderService;
    this.identity = identity;
    this.orgs = orgs;
  }

  /** Returns the ACL configuration of a folder; requires {@code MANAGE}. */
  @Transactional(readOnly = true)
  public FolderPermissionsResponse getPermissions(UUID folderId) {
    DocumentFolder folder =
        folderService.requireFolderWithPermission(folderId, FolderPermission.MANAGE);
    List<FolderAclDto> entries =
        acls.findByFolderId(folderId).stream()
            .map(a -> new FolderAclDto(a.getTargetType(), a.getTargetId(), a.getPermission()))
            .toList();
    return new FolderPermissionsResponse(folderId, folder.isInheritParent(), entries);
  }

  /** Replaces ACL configuration on a folder; requires {@code MANAGE}. */
  @Transactional
  public FolderPermissionsResponse updatePermissions(UUID folderId, FolderPermissionsRequest req) {
    DocumentFolder folder =
        folderService.requireFolderWithPermission(folderId, FolderPermission.MANAGE);

    folder.setInheritParent(req.inheritParent());
    folders.save(folder);

    acls.deleteByFolderId(folderId);
    acls.flush();

    if (req.inheritParent()) {
      return new FolderPermissionsResponse(folderId, true, List.of());
    }

    Set<String> seenTargets = new HashSet<>();
    List<DocumentFolderAcl> toSave = new ArrayList<>();
    for (FolderAclDto dto : req.entries()) {
      UUID targetId = normalizeAndValidateTarget(folder.getCompanyId(), dto);
      String key = dto.targetType().name() + ":" + (targetId == null ? "ALL" : targetId);
      if (!seenTargets.add(key)) {
        throw new BusinessException(
            DocumentErrorCode.DOC_INVALID_ACL_TARGET, "Duplicate ACL target: " + key);
      }
      toSave.add(
          new DocumentFolderAcl(
              folder.getGroupId(),
              folder.getCompanyId(),
              folderId,
              dto.targetType(),
              targetId,
              dto.permission()));
    }
    List<DocumentFolderAcl> saved = acls.saveAll(toSave);
    return new FolderPermissionsResponse(
        folderId,
        false,
        saved.stream()
            .map(a -> new FolderAclDto(a.getTargetType(), a.getTargetId(), a.getPermission()))
            .toList());
  }

  private UUID normalizeAndValidateTarget(UUID companyId, FolderAclDto dto) {
    if (dto.targetType() == FolderAclTargetType.ALL_COMPANY) {
      return null;
    }
    if (dto.targetId() == null) {
      throw new BusinessException(
          DocumentErrorCode.DOC_INVALID_ACL_TARGET, "targetId required for " + dto.targetType());
    }
    boolean valid =
        switch (dto.targetType()) {
          case ROLE -> identity.roleExistsInCompany(companyId, dto.targetId());
          case UNIT -> orgs.unitCompanyId(dto.targetId()).map(companyId::equals).orElse(false);
          case ALL_COMPANY -> true;
        };
    if (!valid) {
      throw new BusinessException(
          DocumentErrorCode.DOC_INVALID_ACL_TARGET, "Invalid ACL target for company");
    }
    return dto.targetId();
  }
}
