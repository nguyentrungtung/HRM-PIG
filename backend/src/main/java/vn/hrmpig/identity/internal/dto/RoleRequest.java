package vn.hrmpig.identity.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import vn.hrmpig.identity.internal.entity.RoleScope;

/**
 * Create or update a role (US-08). "Nhân bản" = the client fills this from the source role.
 *
 * @param name 1–100 characters, unique in the company (case-insensitive)
 * @param scope data scope
 * @param viewSensitive may see sensitive fields (BR-03)
 * @param permissions granted actions; duplicates are ignored
 * @param version the version the editor saw; required on update, ignored on create
 */
public record RoleRequest(
    @NotBlank @Size(max = 100) String name,
    @NotNull RoleScope scope,
    boolean viewSensitive,
    @NotNull @Size(max = 100) List<@NotNull @Valid PermissionDto> permissions,
    @Min(0) Long version) {}
