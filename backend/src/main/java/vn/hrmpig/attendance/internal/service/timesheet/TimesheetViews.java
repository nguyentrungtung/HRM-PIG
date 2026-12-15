package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.internal.dto.TimesheetDayDto;
import vn.hrmpig.attendance.internal.dto.TimesheetDayManualDto;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetTotalsDto;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.Manual;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;

/** Turns stored or computed days into the timesheet the caller may see (AC30). */
@Component
class TimesheetViews {

  /**
   * The header of a timesheet view.
   *
   * @param companyId the company
   * @param month the month
   * @param status DRAFT, CLOSED or PREVIEW
   * @param computedAt when computed, or null
   * @param computedByName who computed it, or null
   */
  record Header(
      UUID companyId,
      YearMonth month,
      String status,
      java.time.Instant computedAt,
      String computedByName) {}

  private final EmployeeFacade employees;
  private final OrganizationFacade organization;

  TimesheetViews(EmployeeFacade employees, OrganizationFacade organization) {
    this.employees = employees;
    this.organization = organization;
  }

  /** The timesheet of {@code days} limited to the employees {@code caller} reaches. */
  TimesheetResponse view(
      Header header, TimesheetRule rule, List<StoredDay> days, CallerAccess caller) {
    YearMonth month = header.month();
    Map<UUID, EmploymentSpan> staff =
        employees.employedBetween(header.companyId(), month.atDay(1), month.atEndOfMonth()).stream()
            .filter(e -> caller.reaches(header.companyId(), e.unitId(), e.accountId()))
            .collect(Collectors.toMap(EmploymentSpan::id, e -> e, (a, b) -> a, LinkedHashMap::new));
    Map<UUID, List<StoredDay>> byEmployee =
        days.stream()
            .filter(d -> staff.containsKey(d.employeeId()))
            .collect(Collectors.groupingBy(StoredDay::employeeId));
    Map<UUID, String> unitNames =
        organization.unitNames(
            staff.values().stream()
                .map(EmploymentSpan::unitId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
    List<TimesheetRowResponse> rows = new ArrayList<>();
    for (EmploymentSpan e : staff.values()) {
      List<StoredDay> own = byEmployee.get(e.id());
      if (own != null) {
        rows.add(row(e, unitNames.get(e.unitId()), own, rule));
      }
    }
    return new TimesheetResponse(
        header.companyId(),
        month.toString(),
        header.status(),
        header.computedAt(),
        header.computedByName(),
        rule.lateBuckets(),
        AttendanceRuleService.legendOf(rule),
        rows);
  }

  /** One employee's line. */
  TimesheetRowResponse row(
      EmploymentSpan employee, String unitName, List<StoredDay> days, TimesheetRule rule) {
    List<StoredDay> sorted = days.stream().sorted(Comparator.comparing(StoredDay::date)).toList();
    return new TimesheetRowResponse(
        employee.id(),
        employee.code(),
        employee.fullName(),
        employee.unitId(),
        unitName,
        sorted.stream().map(TimesheetViews::day).toList(),
        totals(sorted, rule));
  }

  /** The unit name of {@code employee}, or null. */
  String unitName(EmploymentSpan employee) {
    return employee.unitId() == null
        ? null
        : organization.unitNames(List.of(employee.unitId())).get(employee.unitId());
  }

  private static TimesheetDayDto day(StoredDay d) {
    DayResult r = d.result();
    Manual m = d.manual();
    return new TimesheetDayDto(
        d.date(),
        r.symbol(),
        r.standardUnits(),
        r.workUnits(),
        r.lateMinutes(),
        r.earlyMinutes(),
        r.lateStayMinutes(),
        d.overtimeHours() == null ? BigDecimal.ZERO : d.overtimeHours(),
        r.missingData(),
        r.flags().stream().map(Enum::name).sorted().toList(),
        m == null
            ? null
            : new TimesheetDayManualDto(
                m.codes(), m.lateMinutes(), m.earlyMinutes(), m.reason(), m.byName(), m.at()));
  }

  private static TimesheetTotalsDto totals(List<StoredDay> days, TimesheetRule rule) {
    MonthTotals t = MonthTotals.of(days.stream().map(StoredDay::result).toList(), rule);
    Map<String, BigDecimal> absence = new LinkedHashMap<>();
    t.absenceUnits().entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .forEach(e -> absence.put(e.getKey().name(), e.getValue()));
    BigDecimal overtime =
        days.stream()
            .map(StoredDay::overtimeHours)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new TimesheetTotalsDto(
        t.standardUnits(),
        t.workUnits(),
        t.paidUnits(),
        t.absentUnits(),
        absence,
        t.missingDays(),
        t.lateCounts(),
        t.lateMinutes(),
        t.earlyCount(),
        t.earlyMinutes(),
        t.lateStayMinutes(),
        overtime);
  }

  /** Days computed in memory, shaped like stored ones (for "Tính thử"). */
  static List<StoredDay> unsaved(List<TimesheetDayStore.DayRow> rows) {
    return rows.stream()
        .map(
            r -> new StoredDay(null, r.employeeId(), r.date(), r.result(), r.overtimeHours(), null))
        .toList();
  }

  static Map<LocalDate, Manual> manualByDate(List<StoredDay> days) {
    return days.stream()
        .filter(d -> d.manual() != null)
        .collect(Collectors.toMap(StoredDay::date, StoredDay::manual));
  }
}
