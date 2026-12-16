package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.internal.dto.TimesheetDayDto;
import vn.hrmpig.attendance.internal.dto.TimesheetDayManualDto;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetTotalsDto;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.Manual;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;

/** Turns stored or computed days into the timesheet the caller may see (AC30). */
@Component
class TimesheetViews {

  private static final LocalDate EVER = LocalDate.of(1900, 1, 1);
  private static final LocalDate NEVER = LocalDate.of(9999, 12, 31);

  /**
   * The header of a timesheet view.
   *
   * @param companyId the company
   * @param month the month
   * @param status DRAFT, CLOSED or PREVIEW
   * @param computedAt when computed, or null
   * @param computedByName who computed it, or null
   * @param closedAt when closed, or null
   * @param closedByName who closed it, or null
   * @param versions how many times it was closed
   */
  record Header(
      UUID companyId,
      YearMonth month,
      String status,
      Instant computedAt,
      String computedByName,
      Instant closedAt,
      String closedByName,
      int versions) {}

  private final EmployeeFacade employees;
  private final OrganizationFacade organization;

  TimesheetViews(EmployeeFacade employees, OrganizationFacade organization) {
    this.employees = employees;
    this.organization = organization;
  }

  /** The timesheet of {@code days} limited to the employees {@code caller} reaches. */
  TimesheetResponse view(
      Header header, TimesheetRule rule, List<StoredDay> days, CallerAccess caller) {
    return build(
        header, rule, days, e -> caller.reaches(header.companyId(), e.unitId(), e.accountId()));
  }

  /** The whole timesheet, every employee: what a version keeps (AC32). */
  TimesheetResponse viewAll(Header header, TimesheetRule rule, List<StoredDay> days) {
    return build(header, rule, days, e -> true);
  }

  /** Only {@code employeeId}'s line: the employee's own timesheet (AC19). */
  TimesheetResponse only(Header header, TimesheetRule rule, List<StoredDay> days, UUID employeeId) {
    return build(header, rule, days, e -> e.id().equals(employeeId));
  }

  /** {@code sheet} limited to the employees {@code caller} reaches (a stored version). */
  TimesheetResponse limit(TimesheetResponse sheet, CallerAccess caller) {
    Map<UUID, EmploymentSpan> staff =
        employees.employedBetween(sheet.companyId(), EVER, NEVER).stream()
            .collect(Collectors.toMap(EmploymentSpan::id, e -> e));
    List<TimesheetRowResponse> rows =
        sheet.rows().stream()
            .filter(r -> {
              EmploymentSpan e = staff.get(r.employeeId());
              return caller.reaches(
                  sheet.companyId(), r.unitId(), e == null ? null : e.accountId());
            })
            .toList();
    return new TimesheetResponse(
        sheet.companyId(),
        sheet.month(),
        sheet.status(),
        sheet.computedAt(),
        sheet.computedByName(),
        sheet.closedAt(),
        sheet.closedByName(),
        sheet.versions(),
        sheet.lateBuckets(),
        sheet.legend(),
        rows);
  }

  private TimesheetResponse build(
      Header header, TimesheetRule rule, List<StoredDay> days, Predicate<EmploymentSpan> shown) {
    YearMonth month = header.month();
    boolean closed = Timesheet.Status.CLOSED.name().equals(header.status());
    LocalDate from = closed ? EVER : month.atDay(1);
    LocalDate to = closed ? NEVER : month.atEndOfMonth();
    Map<UUID, EmploymentSpan> staff =
        employees.employedBetween(header.companyId(), from, to).stream()
            .filter(shown)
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
        header.closedAt(),
        header.closedByName(),
        header.versions(),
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
                m.codes(), m.lateMinutes(), m.earlyMinutes(), m.reason(), m.byName(), m.at()),
        d.applyLeave(),
        d.leaveApplied() == null ? BigDecimal.ZERO : d.leaveApplied());
  }

  private static TimesheetTotalsDto totals(List<StoredDay> days, TimesheetRule rule) {
    MonthTotals t = MonthTotals.of(days.stream().map(StoredDay::result).toList(), rule);
    Map<String, BigDecimal> absence = new LinkedHashMap<>();
    t.absenceUnits().entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .forEach(e -> absence.put(e.getKey().name(), e.getValue()));
    BigDecimal overtime = BigDecimal.ZERO;
    BigDecimal weighted = BigDecimal.ZERO;
    String holiday = rule.symbol(TimesheetRule.HOLIDAY);
    for (StoredDay d : days) {
      BigDecimal hours = d.overtimeHours() == null ? BigDecimal.ZERO : d.overtimeHours();
      int rate =
          holiday.equals(d.result().symbol())
              ? rule.overtime().holiday()
              : d.result().standardUnits().signum() == 0
                  ? rule.overtime().weeklyOff()
                  : rule.overtime().weekday();
      overtime = overtime.add(hours);
      weighted = weighted.add(hours.multiply(BigDecimal.valueOf(rate)).movePointLeft(2));
    }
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
        overtime,
        weighted.setScale(2, RoundingMode.HALF_UP),
        t.holidayUnits(),
        t.unpaidUnits(),
        t.insuranceUnits(),
        t.noSocialInsurance());
  }

  /** Days computed in memory, shaped like stored ones (for "Tính thử"). */
  static List<StoredDay> unsaved(List<TimesheetDayStore.DayRow> rows) {
    return rows.stream()
        .map(r ->
            new StoredDay(
                null,
                r.employeeId(),
                r.date(),
                r.result(),
                r.overtimeHours(),
                null,
                false,
                BigDecimal.ZERO))
        .toList();
  }

  static Map<LocalDate, StoredDay> byDate(List<StoredDay> days) {
    return days.stream().collect(Collectors.toMap(StoredDay::date, d -> d));
  }
}
