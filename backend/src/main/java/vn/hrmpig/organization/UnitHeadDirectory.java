package vn.hrmpig.organization;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * SPI: who may head a unit, and their names (TASK-026 AC9). Implemented by the employee module,
 * which owns the records; organization does not depend on it.
 */
public interface UnitHeadDirectory {

  /**
   * Whether the employee may head a unit of the company.
   *
   * @param companyId company of the unit
   * @param employeeId the proposed head
   * @return true when the employee works in that company now
   */
  boolean mayHead(UUID companyId, UUID employeeId);

  /**
   * Names of unit heads, for showing them.
   *
   * @param employeeIds heads to show
   * @return full name by id, for the visible ones
   */
  Map<UUID, String> names(Collection<UUID> employeeIds);
}
