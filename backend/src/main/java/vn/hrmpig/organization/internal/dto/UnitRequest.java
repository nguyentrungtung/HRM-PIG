package vn.hrmpig.organization.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import vn.hrmpig.organization.internal.entity.UnitType;

/**
 * Create a unit, or update one ({@code parentId} is ignored on update — use move).
 *
 * @param code unit code, unique in the company (AC5)
 * @param name display name
 * @param type branch or department
 * @param parentId parent unit of the same company, {@code null} = top level
 * @param version the version the editor saw; required on update, ignored on create (TASK-049)
 */
public record UnitRequest(
    @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9_-]+") String code,
    @NotBlank @Size(max = 200) String name,
    @NotNull UnitType type,
    UUID parentId,
    @Min(0) Long version) {}
