package vn.hrmpig.document.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Request payload to replace ACL rules on a folder. */
public record FolderPermissionsRequest(
    boolean inheritParent, @NotNull List<@Valid FolderAclDto> entries) {}
