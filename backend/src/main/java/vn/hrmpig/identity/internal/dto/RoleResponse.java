package vn.hrmpig.identity.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.entity.RoleTemplate;

/**
 * A role of a company.
 *
 * @param id role id
 * @param companyId its company
 * @param name display name
 * @param scope data scope
 * @param viewSensitive may see sensitive fields
 * @param template template it came from, or {@code null}
 * @param permissions granted actions, sorted
 * @param version optimistic-lock version, sent back on update
 */
public record RoleResponse(
    UUID id,
    UUID companyId,
    String name,
    RoleScope scope,
    boolean viewSensitive,
    RoleTemplate template,
    List<PermissionDto> permissions,
    long version) {}
