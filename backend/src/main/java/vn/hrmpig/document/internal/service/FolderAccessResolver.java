package vn.hrmpig.document.internal.service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.document.internal.dto.FolderTreeResponse;
import vn.hrmpig.document.internal.entity.DocumentFolder;
import vn.hrmpig.document.internal.entity.DocumentFolderAcl;
import vn.hrmpig.document.internal.entity.FolderAclTargetType;
import vn.hrmpig.document.internal.entity.FolderPermission;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;

/**
 * Resolves effective folder permissions for a caller (BR-24, US-26).
 *
 * <ul>
 *   <li>System admin or caller with {@code DOCUMENTS:UPDATE} and {@code DOCUMENTS:DELETE} in the
 *       company holds {@link FolderPermission#MANAGE}.
 *   <li>Otherwise walks up to the nearest folder with {@code inheritParent = false} (or root) and
 *       picks the highest matching ACL among {@code ALL_COMPANY}, {@code ROLE}, and {@code UNIT}
 *       (including ancestor units).
 * </ul>
 */
@Component
public class FolderAccessResolver {

  private final IdentityFacade identity;
  private final EmployeeScopeLookup employeeScope;
  private final OrganizationFacade orgs;

  FolderAccessResolver(
      IdentityFacade identity, EmployeeScopeLookup employeeScope, OrganizationFacade orgs) {
    this.identity = identity;
    this.employeeScope = employeeScope;
    this.orgs = orgs;
  }

  /** Precomputed principal attributes of the caller in one company. */
  public record CallerPrincipals(
      boolean companyManager, Set<UUID> roleIds, Set<UUID> unitAncestryIds) {}

  /** Loads caller role and unit ancestry once per request for a company. */
  public CallerPrincipals principals(CallerAccess caller, UUID companyId) {
    boolean manager =
        caller.systemAdmin()
            || (caller.can(companyId, Feature.DOCUMENTS, Action.UPDATE)
                && caller.can(companyId, Feature.DOCUMENTS, Action.DELETE));
    if (manager) {
      return new CallerPrincipals(true, Set.of(), Set.of());
    }
    Set<UUID> roleIds = identity.callerRoleIds(caller.accountId(), companyId);
    Set<UUID> unitIds =
        employeeScope
            .findUnitIdByAccount(companyId, caller.accountId())
            .map(unitId ->
                orgs.unitAncestry(unitId).stream()
                    .map(UnitLink::unitId)
                    .collect(java.util.stream.Collectors.toUnmodifiableSet()))
            .orElse(Set.of());
    return new CallerPrincipals(false, roleIds, unitIds);
  }

  /** Resolves effective permission for {@code folderId} given preloaded folder & ACL maps. */
  public Optional<FolderPermission> resolve(
      UUID folderId,
      CallerPrincipals principals,
      Map<UUID, DocumentFolder> foldersById,
      Map<UUID, List<DocumentFolderAcl>> aclsByFolderId) {
    if (principals.companyManager()) {
      return Optional.of(FolderPermission.MANAGE);
    }
    DocumentFolder source = findEffectiveSourceFolder(folderId, foldersById, aclsByFolderId);
    if (source == null) {
      return Optional.empty();
    }
    List<DocumentFolderAcl> acls = aclsByFolderId.getOrDefault(source.getId(), List.of());
    FolderPermission best = null;
    for (DocumentFolderAcl acl : acls) {
      if (matches(acl, principals)) {
        best = FolderPermission.max(best, acl.getPermission());
      }
    }
    return Optional.ofNullable(best);
  }

  private DocumentFolder findEffectiveSourceFolder(
      UUID folderId,
      Map<UUID, DocumentFolder> foldersById,
      Map<UUID, List<DocumentFolderAcl>> aclsByFolderId) {
    UUID currentId = folderId;
    int guard = 0;
    while (currentId != null && guard++ <= foldersById.size() + 1) {
      DocumentFolder folder = foldersById.get(currentId);
      if (folder == null) {
        return null;
      }
      if (!folder.isInheritParent()) {
        return folder;
      }
      List<DocumentFolderAcl> ownAcls = aclsByFolderId.getOrDefault(folder.getId(), List.of());
      if (!ownAcls.isEmpty() || folder.getParentId() == null) {
        return folder;
      }
      currentId = folder.getParentId();
    }
    return null;
  }

  private boolean matches(DocumentFolderAcl acl, CallerPrincipals principals) {
    if (acl.getTargetType() == FolderAclTargetType.ALL_COMPANY) {
      return true;
    }
    if (acl.getTargetId() == null) {
      return false;
    }
    return switch (acl.getTargetType()) {
      case ROLE -> principals.roleIds().contains(acl.getTargetId());
      case UNIT -> principals.unitAncestryIds().contains(acl.getTargetId());
      case ALL_COMPANY -> true;
    };
  }

  /** Groups ACLs by folder id for O(1) lookup. */
  public static Map<UUID, List<DocumentFolderAcl>> groupAcls(List<DocumentFolderAcl> acls) {
    Map<UUID, List<DocumentFolderAcl>> map = new HashMap<>();
    for (DocumentFolderAcl acl : acls) {
      map.computeIfAbsent(acl.getFolderId(), k -> new java.util.ArrayList<>()).add(acl);
    }
    return map;
  }

  /** Indexes folders by id preserving iteration order. */
  public static Map<UUID, DocumentFolder> indexById(List<DocumentFolder> all) {
    Map<UUID, DocumentFolder> byId = new LinkedHashMap<>();
    for (DocumentFolder f : all) {
      byId.put(f.getId(), f);
    }
    return byId;
  }

  /** Ensures moving {@code folderId} under {@code targetParentId} does not create a cycle. */
  public static boolean createsCycle(
      UUID folderId, UUID targetParentId, Map<UUID, DocumentFolder> byId) {
    UUID cursor = targetParentId;
    int guard = 0;
    while (cursor != null && guard++ <= byId.size() + 1) {
      if (folderId.equals(cursor)) {
        return true;
      }
      DocumentFolder f = byId.get(cursor);
      cursor = f == null ? null : f.getParentId();
    }
    return false;
  }

  /** Builds a filtered folder tree keeping only folders visible to the caller. */
  public static List<FolderTreeResponse> buildTree(
      UUID parentId, List<DocumentFolder> all, Map<UUID, FolderPermission> effectiveMap) {
    List<FolderTreeResponse> result = new java.util.ArrayList<>();
    for (DocumentFolder f : all) {
      if (Objects.equals(parentId, f.getParentId())) {
        List<FolderTreeResponse> children = buildTree(f.getId(), all, effectiveMap);
        FolderPermission perm = effectiveMap.get(f.getId());
        if (perm != null) {
          result.add(
              new FolderTreeResponse(
                  f.getId(),
                  f.getCompanyId(),
                  f.getParentId(),
                  f.getName(),
                  f.isInheritParent(),
                  perm,
                  children));
        } else if (!children.isEmpty()) {
          result.addAll(children);
        }
      }
    }
    return result;
  }
}
