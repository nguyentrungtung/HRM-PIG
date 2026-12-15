package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
}
