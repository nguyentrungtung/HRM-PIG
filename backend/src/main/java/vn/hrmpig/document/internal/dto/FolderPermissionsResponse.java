package vn.hrmpig.document.internal.dto;

import java.util.List;
import java.util.UUID;

/** Folder ACL settings returned to folder managers. */
public record FolderPermissionsResponse(
    UUID folderId, boolean inheritParent, List<FolderAclDto> entries) {}
