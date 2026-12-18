package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.ClosedMonthHeader;
import vn.hrmpig.attendance.ClosedMonthTimesheet;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.attendance.internal.dto.AttendanceSymbolDto;
import vn.hrmpig.attendance.internal.dto.TimesheetDayDto;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetTotalsDto;
import vn.hrmpig.attendance.internal.dto.TimesheetVersionResponse;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;

/** Reads one employee's monthly timesheet totals for cross-module payroll consumers (BR-26). */
@Component
public class TimesheetSummaryReader {

  private final TimesheetRepository timesheets;
  private final TimesheetDayStore store;
  private final AttendanceRuleService rules;
  private final TimesheetVersionStore versions;

  TimesheetSummaryReader(
      TimesheetRepository timesheets,
      TimesheetDayStore store,
      AttendanceRuleService rules,
      TimesheetVersionStore versions) {
    this.timesheets = timesheets;
    this.store = store;
    this.rules = rules;
    this.versions = versions;
  }

  /** Summarises one employee's stored timesheet for {@code month}, if computed. */
  @Transactional(readOnly = true)
  public Optional<EmployeeTimesheetSummary> read(UUID companyId, UUID employeeId, YearMonth month) {
    Optional<Timesheet> found = timesheets.findByCompanyIdAndMonth(companyId, month.atDay(1));
    if (found.isEmpty()) {
      return Optional.empty();
    }
    Timesheet sheet = found.get();
    if (sheet.getStatus() == Timesheet.Status.CLOSED && sheet.getVersions() > 0) {
      Optional<EmployeeTimesheetSummary> snapped = fromClosedSnapshot(sheet, employeeId);
      if (snapped.isPresent()) {
        return snapped;
      }
    }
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

  /**
   * Reads lightweight header metadata of a {@code CLOSED} timesheet without touching the snapshot
   * JSONB (FR-43, BR-29, TASK-079).
   */
  @Transactional(readOnly = true)
  public Optional<ClosedMonthHeader> readClosedHeader(UUID companyId, YearMonth month) {
    return timesheets
        .findByCompanyIdAndMonth(companyId, month.atDay(1))
        .filter(sheet -> sheet.getStatus() == Timesheet.Status.CLOSED && sheet.getVersions() > 0)
        .map(sheet ->
            new ClosedMonthHeader(sheet.getId(), sheet.getVersions(), sheet.getClosedAt()));
  }

  /** Reads all employee summaries from a {@code CLOSED} timesheet snapshot in one query (BR-29). */
  @Transactional(readOnly = true)
  public Optional<ClosedMonthTimesheet> readClosedMonth(
      UUID companyId, YearMonth month, int standardWorkdays) {
    Optional<Timesheet> found = timesheets.findByCompanyIdAndMonth(companyId, month.atDay(1));
    if (found.isEmpty()) {
      return Optional.empty();
    }
    Timesheet sheet = found.get();
    if (sheet.getStatus() != Timesheet.Status.CLOSED || sheet.getVersions() <= 0) {
      return Optional.empty();
    }
    Optional<TimesheetVersionResponse> latest = versions.get(sheet.getId(), sheet.getVersions());
    if (latest.isEmpty() || latest.get().sheet() == null) {
      return Optional.empty();
    }
    TimesheetResponse snapshot = latest.get().sheet();
    String holidaySymbol = resolveHolidaySymbol(snapshot);
    Map<UUID, EmployeeTimesheetSummary> byEmployee = new LinkedHashMap<>();
    for (TimesheetRowResponse row : snapshot.rows()) {
      byEmployee.put(row.employeeId(), toClosedSummary(sheet, row, holidaySymbol));
    }
    return Optional.of(
        new ClosedMonthTimesheet(
            sheet.getId(), sheet.getVersions(), sheet.getClosedAt(), standardWorkdays, byEmployee));
  }

  private Optional<EmployeeTimesheetSummary> fromClosedSnapshot(Timesheet sheet, UUID employeeId) {
    Optional<TimesheetVersionResponse> latest = versions.get(sheet.getId(), sheet.getVersions());
    if (latest.isEmpty() || latest.get().sheet() == null) {
      return Optional.empty();
    }
    TimesheetResponse snapshot = latest.get().sheet();
    Optional<TimesheetRowResponse> rowOpt =
        snapshot.rows().stream().filter(r -> employeeId.equals(r.employeeId())).findFirst();
    if (rowOpt.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(toClosedSummary(sheet, rowOpt.get(), resolveHolidaySymbol(snapshot)));
  }

  private static String resolveHolidaySymbol(TimesheetResponse snapshot) {
    return snapshot.legend().stream()
        .filter(s -> TimesheetRule.HOLIDAY.equals(s.code()))
        .map(AttendanceSymbolDto::symbol)
        .findFirst()
        .orElse(TimesheetRule.DEFAULT_SYMBOLS.get(TimesheetRule.HOLIDAY));
  }

  private static EmployeeTimesheetSummary toClosedSummary(
      Timesheet sheet, TimesheetRowResponse row, String holidaySymbol) {
    TimesheetTotalsDto totals = row.totals();
    BigDecimal[] ot = splitSnapshotOvertime(row.days(), holidaySymbol);
    return new EmployeeTimesheetSummary(
        sheet.getStatus().name(),
        totals.standardUnits(),
        totals.workUnits(),
        totals.paidUnits(),
        totals.absenceUnits().getOrDefault(AbsenceKind.ANNUAL.name(), BigDecimal.ZERO),
        totals.holidayUnits(),
        totals.unpaidUnits(),
        totals.lateMinutes(),
        totals.earlyMinutes(),
        ot[0],
        ot[1],
        ot[2]);
  }

  private static BigDecimal[] splitSnapshotOvertime(
      List<TimesheetDayDto> days, String holidaySymbol) {
    BigDecimal weekday = BigDecimal.ZERO;
    BigDecimal weeklyOff = BigDecimal.ZERO;
    BigDecimal holiday = BigDecimal.ZERO;
    for (TimesheetDayDto day : days) {
      BigDecimal hours = day.overtimeHours() == null ? BigDecimal.ZERO : day.overtimeHours();
      if (holidaySymbol.equals(day.symbol())) {
        holiday = holiday.add(hours);
      } else if (day.standardUnits().signum() == 0) {
        weeklyOff = weeklyOff.add(hours);
      } else {
        weekday = weekday.add(hours);
      }
    }
    return new BigDecimal[] {weekday, weeklyOff, holiday};
  }

  private static BigDecimal[] splitOvertime(List<StoredDay> days, TimesheetRule rule) {
    BigDecimal weekday = BigDecimal.ZERO;
    BigDecimal weeklyOff = BigDecimal.ZERO;
    BigDecimal holiday = BigDecimal.ZERO;
    String holidaySymbol = rule.symbol(TimesheetRule.HOLIDAY);
    for (StoredDay day : days) {
      BigDecimal hours = day.overtimeHours() == null ? BigDecimal.ZERO : day.overtimeHours();
      if (day.result().holidayUnits().signum() > 0 || holidaySymbol.equals(day.result().symbol())) {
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
