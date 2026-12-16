package vn.hrmpig.organization;

import java.util.UUID;

/**
 * Summary of a unit visible to the caller (TASK-025).
 *
 * @param id unit id
 * @param companyId owning company id
 * @param parentId parent unit id, or {@code null} for top-level units
 * @param code unit code
 * @param name unit name
 */
public record UnitSummary(UUID id, UUID companyId, UUID parentId, String code, String name) {}
