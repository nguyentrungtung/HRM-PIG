package vn.hrmpig.employee.internal.dto;

import java.util.UUID;

/**
 * Optional query filters for the group-wide internal directory (US-28, TASK-042).
 *
 * @param q search keyword (case- and accent-insensitive)
 * @param companyId optional company filter
 * @param unitId optional unit filter (includes active concurrent posts)
 * @param includeSubunits whether {@code unitId} includes sub-units (defaults to {@code true})
 */
public record DirectoryFilter(String q, UUID companyId, UUID unitId, Boolean includeSubunits) {

  /** Returns {@code true} unless {@code includeSubunits} was explicitly set to {@code false}. */
  public boolean includeSubunitsOrDefault() {
    return includeSubunits == null || includeSubunits;
  }
}
