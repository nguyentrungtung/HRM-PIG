package vn.hrmpig.attendance;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Frozen monthly attendance summaries of every employee in a {@code CLOSED} timesheet for payroll
 * calculation (FR-43, FR-44, BR-29).
 *
 * @param timesheetId closed {@code att_timesheet.id}
 * @param versionNumber closed snapshot version number
 * @param closedAt timestamp when the timesheet was closed
 * @param standardWorkdays company monthly standard workdays fallback
 * @param byEmployeeId attendance summaries keyed by employee id
 */
public record ClosedMonthTimesheet(
    UUID timesheetId,
    int versionNumber,
    Instant closedAt,
    int standardWorkdays,
    Map<UUID, EmployeeTimesheetSummary> byEmployeeId) {

  /** Copies the employee summary map defensively. */
  public ClosedMonthTimesheet {
    byEmployeeId = byEmployeeId == null ? Map.of() : Map.copyOf(byEmployeeId);
  }
}
