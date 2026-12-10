package vn.hrmpig.employee.internal.dto;

import java.util.UUID;

/**
 * Result of create / update; the client opens the record to see it (that view is logged).
 *
 * @param id record id
 * @param code employee code
 * @param version new version
 */
public record EmployeeSaved(UUID id, String code, long version) {}
