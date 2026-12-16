package vn.hrmpig.attendance.internal.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.HolidayItem;
import vn.hrmpig.attendance.ShiftSpec;

/** Delegates public schedule questions of the attendance module. */
@Service
class AttendanceFacadeImpl implements AttendanceFacade {

  private final ShiftAssignmentService assignments;
  private final WorkScheduleService schedules;

  AttendanceFacadeImpl(ShiftAssignmentService assignments, WorkScheduleService schedules) {
    this.assignments = assignments;
    this.schedules = schedules;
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
  public List<HolidayItem> holidays(UUID companyId, LocalDate from, LocalDate to) {
    return schedules.holidaysBetween(companyId, from, to);
  }
}
