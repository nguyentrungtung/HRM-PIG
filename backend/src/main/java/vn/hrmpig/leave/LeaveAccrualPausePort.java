package vn.hrmpig.leave;

import java.util.Set;
import java.util.UUID;

/**
 * Months in which annual leave does not accrue for an employee (TASK-036 AC33): a closed timesheet
 * with 14 or more units of unpaid leave. Implemented by the attendance module; without it no month
 * is paused.
 */
public interface LeaveAccrualPausePort {

  /**
   * Paused months of {@code year}.
   *
   * @param companyId the company
   * @param employeeId the employee
   * @param year calendar year
   * @return months 1..12 without accrual
   */
  Set<Integer> pausedMonths(UUID companyId, UUID employeeId, int year);
}
