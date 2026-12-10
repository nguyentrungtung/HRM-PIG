package vn.hrmpig.identity.internal.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * A role to give, with the unit rooting a UNIT-scoped role.
 *
 * @param roleId a role of a company the caller sees
 * @param unitId required for UNIT-scoped roles (a unit of the role's company), ignored otherwise
 */
public record AssignmentDto(@NotNull UUID roleId, UUID unitId) {}
