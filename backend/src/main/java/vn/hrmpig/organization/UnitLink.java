package vn.hrmpig.organization;

import java.util.UUID;

/**
 * One unit on the way from a unit up to its root, for approver lookups (TASK-026).
 *
 * @param unitId the unit
 * @param headEmployeeId its head, or {@code null}
 */
public record UnitLink(UUID unitId, UUID headEmployeeId) {}
