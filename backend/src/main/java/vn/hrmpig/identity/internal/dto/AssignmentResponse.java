package vn.hrmpig.identity.internal.dto;

import java.util.UUID;

/**
 * A role held by an account.
 *
 * @param roleId the role
 * @param roleName its name
 * @param companyId its company
 * @param unitId root unit of a UNIT-scoped role, else {@code null}
 */
public record AssignmentResponse(UUID roleId, String roleName, UUID companyId, UUID unitId) {}
