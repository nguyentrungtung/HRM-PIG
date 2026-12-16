package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;

/** Reads one employee's monthly timesheet totals for cross-module payroll consumers (BR-26). */
@Component
public class TimesheetSummaryReader {

  private final TimesheetRepository timesheets;
  private final TimesheetDayStore store;
  private final AttendanceRuleService rules;

  TimesheetSummaryReader(
      TimesheetRepository timesheets, TimesheetDayStore store, AttendanceRuleService rules) {
    this.timesheets = timesheets;
    this.store = store;
    this.rules = rules;
  }

  /** Summarises one employee's stored timesheet for {@code month}, if computed. */
  @Transactional(readOnly = true)
  public Optional<EmployeeTimesheetSummary> read(UUID companyId, UUID employeeId, YearMonth month) {
    Optional<Timesheet> found = timesheets.findByCompanyIdAndMonth(companyId, month.atDay(1));
    if (found.isEmpty()) {
      return Optional.empty();
    }
    Timesheet sheet = found.get();
    List<StoredDay> days = store.days(sheet.getId(), employeeId);
    if (days.isEmpty()) {
      return Optional.empty();
    }
    TimesheetRule rule = rules.ruleOf(companyId);
    MonthTotals totals = MonthTotals.of(days.stream().map(StoredDay::result).toList(), rule);
    BigDecimal[] ot = splitOvertime(days, rule);
    return Optional.of(
        new EmployeeTimesheetSummary(
            sheet.getStatus().name(),
            totals.standardUnits(),
            totals.workUnits(),
            totals.paidUnits(),
            totals.absenceUnits().getOrDefault(AbsenceKind.ANNUAL, BigDecimal.ZERO),
            totals.holidayUnits(),
            totals.unpaidUnits(),
            totals.lateMinutes(),
            totals.earlyMinutes(),
            ot[0],
            ot[1],
            ot[2]));
  }

  private static BigDecimal[] splitOvertime(List<StoredDay> days, TimesheetRule rule) {
    BigDecimal weekday = BigDecimal.ZERO;
    BigDecimal weeklyOff = BigDecimal.ZERO;
    BigDecimal holiday = BigDecimal.ZERO;
    String holidaySymbol = rule.symbol(TimesheetRule.HOLIDAY);
    for (StoredDay day : days) {
      BigDecimal hours = day.overtimeHours() == null ? BigDecimal.ZERO : day.overtimeHours();
      if (holidaySymbol.equals(day.result().symbol())) {
        holiday = holiday.add(hours);
      } else if (day.result().standardUnits().signum() == 0) {
        weeklyOff = weeklyOff.add(hours);
      } else {
        weekday = weekday.add(hours);
      }
    }
    return new BigDecimal[] {weekday, weeklyOff, holiday};
  }
}
