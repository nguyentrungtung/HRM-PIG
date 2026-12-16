package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What other modules may ask the employee module; answers respect RLS. */
public interface EmployeeFacade {

  /**
   * Routing facts of one record.
   *
   * @param employeeId record id
   * @return the record's routing facts, or empty when unknown or invisible
   */
  Optional<EmployeeProfile> profile(UUID employeeId);

  /**
   * Routing facts of the record linked to a login account.
   *
   * @param accountId login account
   * @return the record linked to the account, or empty
   */
  Optional<EmployeeProfile> profileByAccount(UUID accountId);

  /**
   * Leave and schedule facts of one employee (TASK-032).
   *
   * @param employeeId record id
   * @return summary, or empty when unknown or invisible
   */
  Optional<EmployeeSummary> summary(UUID employeeId);

  /**
   * Employees of {@code companyId} who work at least one day of the range, by employee code
   * (TASK-036): those who left during it are included.
   *
   * @param companyId company id
   * @param from first day
   * @param to last day
   * @return the employees with their employment span
   */
  List<EmploymentSpan> employedBetween(UUID companyId, LocalDate from, LocalDate to);

  /**
   * Active employees of a visible company ordered by employee code (TASK-032).
   *
   * @param companyId company id
   * @return active employees of the company
   */
  List<EmployeeSummary> activeEmployees(UUID companyId);

  /**
   * Lookup map of lowercase attendance code (falling back to employee code when attendanceCode is
   * blank) to employee id for active employees of {@code companyId} (TASK-034).
   *
   * @param companyId company id
   * @return map of lowercase code to employee id
   */
  Map<String, UUID> attendanceCodeMap(UUID companyId);

  /**
   * Gives {@code employeeId} the timekeeper code {@code attendanceCode} (TASK-036 AC28).
   *
   * @param companyId company the employee must belong to (else 404)
   * @param employeeId employee
   * @param attendanceCode code; 409 {@code EMPLOYEE_ATTENDANCE_CODE_EXISTS} when another employee
   *     of the company has it
   */
  void linkAttendanceCode(UUID companyId, UUID employeeId, String attendanceCode);

  /**
   * Computes monthly headcount and contract breakdown per company (US-23, TASK-025).
   *
   * @param companyIds companies to include
   * @param start first day of the reporting month
   * @param end last day of the reporting month
   * @param asOf reference date for contract structure and 30-day expiry counts
   * @return stats per requested company
   */
  List<CompanyHeadcountStats> headcountStats(
      Collection<UUID> companyIds, LocalDate start, LocalDate end, LocalDate asOf);

  /**
   * Computes monthly headcount and contract breakdown per unit of {@code companyId}, assigning each
   * employee to their primary assignment unit at {@code end} (fallback {@code
   * emp_employee.unit_id}).
   *
   * @param companyId company id
   * @param start first day of the reporting month
   * @param end last day of the reporting month
   * @param asOf reference date for contract structure and 30-day expiry counts
   * @return stats per visible unit of the company
   */
  List<UnitHeadcountStats> unitHeadcountStats(
      UUID companyId, LocalDate start, LocalDate end, LocalDate asOf);

  /**
   * Employee display labels ({@code code}, {@code fullName}) for audit log rendering (TASK-025).
   *
   * @param employeeIds employee ids
   * @return map of employee id to label
   */
  Map<UUID, EmployeeLabel> employeeLabels(Collection<UUID> employeeIds);

  /**
   * Target entity ids ({@code EMPLOYEE} + its {@code CONTRACT} and {@code ASSIGNMENT} ids) linked
   * to {@code employeeId} for audit log filtering (US-51).
   *
   * @param employeeId employee id
   * @return set containing {@code employeeId} and all related contract/assignment ids
   */
  Set<UUID> employeeRelatedTargets(UUID employeeId);

  /**
   * Active employees' routing profiles (including {@code managerId}) for {@code companyId}.
   *
   * @param companyId company id
   * @return active profiles of the company
   */
  List<EmployeeProfile> activeProfiles(UUID companyId);

  /**
   * Active employees' birth month and day in {@code companyId}, omitting birth year (BR-36).
   *
   * @param companyId company id
   * @return month/day birthday items
   */
  List<BirthdayItem> activeBirthdays(UUID companyId);

  /**
   * Non-terminated contracts of {@code companyId} ending in {@code [from, to]} (BR-36).
   *
   * @param companyId company id
   * @param from first date
   * @param to last date
   * @return expiring contracts, soonest first
   */
  List<ExpiringContractItem> contractsEndingBetween(UUID companyId, LocalDate from, LocalDate to);

  /**
   * Read-only aggregated HR dashboard metrics, breakdowns, expiring contracts and monthly birthdays
   * within the caller's data scope (US-48).
   *
   * @param query company ids, optional unit subtree filter, month period, and limits
   * @return aggregated dashboard statistics and capped operational lists
   */
  EmployeeDashboardStats hrDashboardStats(EmployeeDashboardStats.DashboardQuery query);
}
