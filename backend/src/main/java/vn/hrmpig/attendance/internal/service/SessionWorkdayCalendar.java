package vn.hrmpig.attendance.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.repository.HolidayRepository;
import vn.hrmpig.attendance.internal.service.schedule.SessionWorkdays;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.workflow.WorkdayCalendarPort;

/**
 * Counts leave days from the employee's shift sessions and the company holidays, replacing the
 * workflow fallback (TASK-036 AC25).
 */
@Service
@Primary
class SessionWorkdayCalendar implements WorkdayCalendarPort {

  private final ShiftAssignmentService assignments;
  private final HolidayRepository holidays;
  private final OrganizationFacade organization;

  SessionWorkdayCalendar(
      ShiftAssignmentService assignments,
      HolidayRepository holidays,
      OrganizationFacade organization) {
    this.assignments = assignments;
    this.holidays = holidays;
    this.organization = organization;
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal workingDays(
      UUID companyId, UUID employeeId, LocalDate from, Half fromHalf, LocalDate to, Half toHalf) {
    Set<Integer> daysOff = Set.copyOf(organization.weeklyDaysOff(companyId).orElse(List.of()));
    Set<LocalDate> holidayDates =
        holidays
            .findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(companyId, from, to)
            .stream()
            .map(Holiday::getHolidayDate)
            .collect(Collectors.toSet());
    return SessionWorkdays.count(
        from,
        fromHalf,
        to,
        toHalf,
        date -> assignments.resolveShift(companyId, employeeId, date),
        daysOff,
        holidayDates);
  }
}
