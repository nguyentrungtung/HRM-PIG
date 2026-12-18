package vn.hrmpig.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the attendance module (US-19, BR-14, BR-15; .agent/rules/project/modules.md). */
public interface AttendanceFacade {

  /**
   * Resolves the effective shift of {@code employeeId} on {@code date} (employee > direct unit >
   * ancestor unit).
   */
  Optional<ShiftSpec> resolveShift(UUID companyId, UUID employeeId, LocalDate date);

  /**
   * Resolves which work-date a punch belongs to according to the employee's effective shift (BR-14:
   * overnight shifts belong to their start date).
   */
  Optional<LocalDate> resolvePunchWorkDate(
      UUID companyId, UUID employeeId, LocalDateTime punchTime);

  /** Computes the monthly standard workdays of a company (BR-15). */
  int standardWorkdays(UUID companyId, YearMonth month);

  /**
   * Returns one employee's computed monthly attendance summary when a timesheet exists for {@code
   * month}.
   */
  Optional<EmployeeTimesheetSummary> employeeMonthSummary(
      UUID companyId, UUID employeeId, YearMonth month);

  /**
   * Returns lightweight header metadata of a {@code CLOSED} monthly timesheet without parsing its
   * JSONB snapshot, or empty when the month is missing or still {@code DRAFT} (FR-43, BR-29).
   */
  Optional<ClosedMonthHeader> closedMonthHeader(UUID companyId, YearMonth month);

  /**
   * Returns all employee summaries of a {@code CLOSED} monthly timesheet in one snapshot read, or
   * empty when the month has no timesheet or is still {@code DRAFT} (FR-43, BR-29).
   */
  Optional<ClosedMonthTimesheet> closedMonthSummaries(UUID companyId, YearMonth month);

  /** Lists company holidays falling inside {@code [from, to]} chronologically (BR-36). */
  List<HolidayItem> holidays(UUID companyId, LocalDate from, LocalDate to);
}
