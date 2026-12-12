package vn.hrmpig.leave;

import java.math.BigDecimal;
import java.util.UUID;

/** Public API of the leave module (US-18, BR-13; .agent/rules/project/modules.md). */
public interface LeaveFacade {

  /**
   * Remaining annual leave days of {@code employeeId} in {@code year}.
   *
   * @param companyId company
   * @param employeeId employee
   * @param year calendar year
   * @return remaining days
   */
  BigDecimal remaining(UUID companyId, UUID employeeId, int year);
}
