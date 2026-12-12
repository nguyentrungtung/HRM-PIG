package vn.hrmpig.document.internal.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import vn.hrmpig.document.internal.entity.FolderAclTargetType;
import vn.hrmpig.document.internal.entity.FolderPermission;

/** Single ACL rule on a company document folder. */
public record FolderAclDto(
    @NotNull FolderAclTargetType targetType, UUID targetId, @NotNull FolderPermission permission) {}
