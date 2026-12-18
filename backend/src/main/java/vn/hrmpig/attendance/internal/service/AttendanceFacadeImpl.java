package vn.hrmpig.attendance.internal.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.ClosedMonthHeader;
import vn.hrmpig.attendance.ClosedMonthTimesheet;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.attendance.HolidayItem;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetSummaryReader;

/** Delegates public schedule and timesheet summary questions of the attendance module. */
@Service
class AttendanceFacadeImpl implements AttendanceFacade {

  private final ShiftAssignmentService assignments;
  private final WorkScheduleService schedules;
  private final TimesheetSummaryReader timesheetSummaries;

  AttendanceFacadeImpl(
      ShiftAssignmentService assignments,
      WorkScheduleService schedules,
      TimesheetSummaryReader timesheetSummaries) {
    this.assignments = assignments;
    this.schedules = schedules;
    this.timesheetSummaries = timesheetSummaries;
  }

  @Override
  public Optional<ShiftSpec> resolveShift(UUID companyId, UUID employeeId, LocalDate date) {
    return assignments.resolveShift(companyId, employeeId, date);
  }

  @Override
  public Optional<LocalDate> resolvePunchWorkDate(
      UUID companyId, UUID employeeId, LocalDateTime punchTime) {
    return assignments.resolvePunchWorkDate(companyId, employeeId, punchTime);
  }

  @Override
  public int standardWorkdays(UUID companyId, YearMonth month) {
    return schedules.standardWorkdays(companyId, month);
  }

  @Override
  public Optional<EmployeeTimesheetSummary> employeeMonthSummary(
      UUID companyId, UUID employeeId, YearMonth month) {
    return timesheetSummaries.read(companyId, employeeId, month);
  }

  @Override
  public Optional<ClosedMonthHeader> closedMonthHeader(UUID companyId, YearMonth month) {
    return timesheetSummaries.readClosedHeader(companyId, month);
  }

  @Override
  public Optional<ClosedMonthTimesheet> closedMonthSummaries(UUID companyId, YearMonth month) {
    return timesheetSummaries.readClosedMonth(
        companyId, month, schedules.standardWorkdays(companyId, month));
  }

  @Override
  public List<HolidayItem> holidays(UUID companyId, LocalDate from, LocalDate to) {
    return schedules.holidaysBetween(companyId, from, to);
  }
}
