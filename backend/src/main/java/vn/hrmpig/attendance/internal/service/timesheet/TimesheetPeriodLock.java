package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.workflow.PeriodLockPort;

/**
 * A closed month is read only (TASK-036 AC4, BR-17): no request, revoke, web punch or imported
 * punch may touch its days until HR reopens it.
 */
@Component
@Primary
public class TimesheetPeriodLock implements PeriodLockPort {

  private final TimesheetRepository timesheets;

  TimesheetPeriodLock(TimesheetRepository timesheets) {
    this.timesheets = timesheets;
  }

  @Override
  public boolean locked(UUID companyId, LocalDate from, LocalDate to) {
    LocalDate last = to == null ? from : to;
    return timesheets.existsByCompanyIdAndStatusAndMonthBetween(
        companyId, Timesheet.Status.CLOSED, from.withDayOfMonth(1), last.withDayOfMonth(1));
  }

  /** The company's closed months. */
  public Set<YearMonth> closedMonths(UUID companyId) {
    return timesheets.closedMonths(companyId).stream()
        .map(YearMonth::from)
        .collect(Collectors.toSet());
  }
}
