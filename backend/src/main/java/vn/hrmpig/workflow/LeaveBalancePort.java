package vn.hrmpig.workflow;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Annual-leave balance behind sending and approving leave requests (BR-13). TASK-028 ships a
 * minimal implementation (a yearly allowance, default 12 days); the leave policy of TASK-032
 * replaces it.
 */
public interface LeaveBalancePort {

  /**
   * Days still free in {@code year}.
   *
   * @param companyId company of the employee
   * @param employeeId the employee
   * @param year calendar year of the leave
   * @return the allowance minus the days already deducted
   */
  BigDecimal remaining(UUID companyId, UUID employeeId, int year);

  /**
   * Takes {@code days} off the balance; called once, when the last step approves.
   *
   * @param groupId group of the employee
   * @param companyId company of the employee
   * @param employeeId the employee
   * @param year calendar year of the leave
   * @param days days to take
   * @return the part of {@code days} taken from carry-over, to hand back to {@link #refund}
   */
  BigDecimal deduct(UUID groupId, UUID companyId, UUID employeeId, int year, BigDecimal days);

  /**
   * Gives back {@code days} of a revoked approved request (TASK-036 AC36).
   *
   * @param groupId group of the employee
   * @param companyId company of the employee
   * @param employeeId the employee
   * @param year calendar year of the leave
   * @param days days to give back
   * @param fromCarryOver the carry-over part {@link #deduct} returned, or null when unknown (the
   *     current year is then given back first)
   */
  void refund(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      int year,
      BigDecimal days,
      BigDecimal fromCarryOver);
}
