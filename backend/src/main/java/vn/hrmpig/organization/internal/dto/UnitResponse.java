package vn.hrmpig.organization.internal.dto;

import java.util.UUID;
import vn.hrmpig.organization.internal.entity.UnitType;

/**
 * A unit; the tree is the flat list linked by {@code parentId}.
 *
 * @param id unit id
 * @param companyId owning company
 * @param parentId parent unit, {@code null} at top level
 * @param code unit code
 * @param name display name
 * @param type branch or department
 * @param headEmployeeId head of the unit, or {@code null}
 * @param headName full name of the head, or {@code null}
 * @param version optimistic-lock version
 */
public record UnitResponse(
    UUID id,
    UUID companyId,
    UUID parentId,
    String code,
    String name,
    UnitType type,
    UUID headEmployeeId,
    String headName,
    long version) {}
