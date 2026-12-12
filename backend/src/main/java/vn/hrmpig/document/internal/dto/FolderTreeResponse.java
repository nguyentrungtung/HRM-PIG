package vn.hrmpig.document.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.document.internal.entity.FolderPermission;

/** Tree node representing a visible company document folder. */
public record FolderTreeResponse(
    UUID id,
    UUID companyId,
    UUID parentId,
    String name,
    boolean inheritParent,
    FolderPermission effectivePermission,
    List<FolderTreeResponse> children) {}
