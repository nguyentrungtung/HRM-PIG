package vn.hrmpig.organization;

import java.util.UUID;

/**
 * SPI: how many employees still belong to a unit. Implemented by the employee module (TASK-017); a
 * unit can be deleted only when every implementation answers 0 (US-01 AC6).
 */
public interface UnitMembershipCounter {

  /** Employees currently assigned to {@code unitId} (not its sub-units). */
  long countEmployees(UUID unitId);
}
