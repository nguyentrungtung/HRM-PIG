package vn.hrmpig.identity.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * The caller's rights in one company where they hold a role (TASK-057).
 *
 * @param companyId the company
 * @param permissions {@code FEATURE:ACTION} authorities there, sorted
 */
public record CompanyPermissionsDto(UUID companyId, List<String> permissions) {}
