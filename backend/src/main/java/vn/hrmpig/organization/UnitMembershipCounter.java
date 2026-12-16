package vn.hrmpig.organization;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * SPI: how many employees still belong to a unit. Implemented by the employee module (TASK-017); a
 * unit can be deleted only when every implementation answers 0 (US-01 AC6).
 */
public interface UnitMembershipCounter {

  /** Employees currently assigned to {@code unitId} (not its sub-units). */
  long countEmployees(UUID unitId);

  /**
   * Counts active primary employees with {@code hireDate <= onDate} per unit in one batch
   * (TASK-042).
   *
   * @param unitIds unit ids to count
   * @param onDate business date (Vietnam time)
   * @return unit id to active primary employee count
   */
  default Map<UUID, Long> countActiveByUnits(Collection<UUID> unitIds, LocalDate onDate) {
    return Map.of();
  }
}
