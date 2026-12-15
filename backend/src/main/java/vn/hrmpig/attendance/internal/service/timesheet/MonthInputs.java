package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;
import vn.hrmpig.attendance.internal.entity.AttendancePunch;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.entity.ReducedHours;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;
import vn.hrmpig.attendance.internal.repository.AttendancePunchRepository;
import vn.hrmpig.attendance.internal.repository.HolidayRepository;
import vn.hrmpig.attendance.internal.repository.ReducedHoursRepository;
import vn.hrmpig.attendance.internal.repository.ShiftAssignmentRepository;
import vn.hrmpig.attendance.internal.repository.ShiftRepository;
import vn.hrmpig.attendance.internal.service.schedule.ShiftScheduleResolver;
import vn.hrmpig.attendance.internal.service.schedule.ShiftScheduleResolver.AssignmentRule;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.workflow.WorkflowFacade;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;

/**
 * Reads everything one company-month needs in a few queries and turns it into one {@link DayInput}
 * per employee and day (TASK-036 §3 C): the shift in force that day, holidays, punches by work
 * date, approved requests and legal reduced hours.
 */
@Component
public class MonthInputs {

  /** Punch times are wall-clock times in Vietnam. */
  static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  /**
   * One employee's month.
   *
   * @param employee who and since when
   * @param days one input per day of the month
   * @param overtimeHours approved overtime hours by day
   */
  public record EmployeeMonth(
      EmploymentSpan employee, List<DayInput> days, Map<LocalDate, BigDecimal> overtimeHours) {}

  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final ShiftAssignmentRepository assignments;
  private final ShiftRepository shifts;
  private final HolidayRepository holidays;
  private final AttendancePunchRepository punches;
  private final ReducedHoursRepository reducedHours;
  private final WorkflowFacade workflow;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  MonthInputs(
      EmployeeFacade employees,
      OrganizationFacade organization,
      ShiftAssignmentRepository assignments,
      ShiftRepository shifts,
      HolidayRepository holidays,
      AttendancePunchRepository punches,
      ReducedHoursRepository reducedHours,
      WorkflowFacade workflow) {
    this.employees = employees;
    this.organization = organization;
    this.assignments = assignments;
    this.shifts = shifts;
    this.holidays = holidays;
    this.punches = punches;
    this.reducedHours = reducedHours;
    this.workflow = workflow;
  }

  /** Every employee employed in {@code month}, by employee code. */
  @Transactional(readOnly = true)
  public List<EmployeeMonth> load(UUID companyId, YearMonth month) {
    return loadStaff(companyId, month, null);
  }

  /** One employee's month, when they work in it. */
  @Transactional(readOnly = true)
  public Optional<EmployeeMonth> loadOne(UUID companyId, YearMonth month, UUID employeeId) {
    return loadStaff(companyId, month, employeeId).stream().findFirst();
  }

  private List<EmployeeMonth> loadStaff(UUID companyId, YearMonth month, UUID only) {
    LocalDate from = month.atDay(1);
    LocalDate to = month.atEndOfMonth();
    List<EmploymentSpan> staff =
        employees.employedBetween(companyId, from, to).stream()
            .filter(e -> only == null || only.equals(e.id()))
            .toList();
    if (staff.isEmpty()) {
      return List.of();
    }
    Company company = company(companyId, from, to);
    List<AttendancePunch> monthPunches =
        only == null
            ? punches.findByCompanyIdAndWorkDateBetween(companyId, from, to)
            : punches.findByCompanyIdAndEmployeeIdAndWorkDateBetweenOrderByPunchedAtAsc(
                companyId, only, from, to);
    Map<UUID, List<AttendancePunch>> punchesByEmployee =
        monthPunches.stream().collect(Collectors.groupingBy(AttendancePunch::getEmployeeId));
    Map<UUID, List<ApprovedRequest>> requestsByEmployee =
        workflow.approvedRequests(companyId, from, to).stream()
            .collect(Collectors.groupingBy(ApprovedRequest::employeeId));
    Map<UUID, List<ReducedHours>> reducedByEmployee =
        reducedHours.findOverlapping(companyId, from, to).stream()
            .collect(Collectors.groupingBy(ReducedHours::getEmployeeId));
    Map<UUID, List<UUID>> cache = new HashMap<>();
    Function<UUID, List<UUID>> ancestry =
        unit ->
            unit == null
                ? List.of()
                : cache.computeIfAbsent(
                    unit,
                    u -> organization.unitAncestry(u).stream().map(UnitLink::unitId).toList());
    List<EmployeeMonth> months = new ArrayList<>();
    for (EmploymentSpan employee : staff) {
      Sources sources =
          new Sources(
              punchesByEmployee.getOrDefault(employee.id(), List.of()),
              requestsByEmployee.getOrDefault(employee.id(), List.of()),
              reducedByEmployee.getOrDefault(employee.id(), List.of()));
      months.add(employeeMonth(employee, ancestry, month, company, sources));
    }
    return months;
  }

  private EmployeeMonth employeeMonth(
      EmploymentSpan employee,
      Function<UUID, List<UUID>> ancestry,
      YearMonth month,
      Company company,
      Sources sources) {
    Map<LocalDate, List<LocalDateTime>> punchesByDay = sources.punchesByDay();
    List<DayInput> days = new ArrayList<>();
    Map<LocalDate, BigDecimal> overtime = new HashMap<>();
    for (int d = 1; d <= month.lengthOfMonth(); d++) {
      LocalDate date = month.atDay(d);
      Optional<ShiftSpec> shift =
          ShiftScheduleResolver.resolveShift(
              employee.id(), ancestry.apply(employee.unitOn(date)), date, company.rules());
      List<ShiftSession> sessions =
          shift.map(s -> s.sessionsOn(date.getDayOfWeek(), company.daysOff())).orElse(List.of());
      RequestCoverage.Cover cover = RequestCoverage.on(date, sources.requests());
      if (cover.overtimeHours().signum() > 0) {
        overtime.put(date, cover.overtimeHours());
      }
      days.add(
          new DayInput(
              date,
              employee.employedOn(date),
              company.holidays().contains(date),
              sessions,
              grace(shift, sources.reduced(), date),
              punchesByDay.getOrDefault(date, List.of()),
              cover.absences(),
              cover.excuses()));
    }
    return new EmployeeMonth(employee, days, overtime);
  }

  private static DayInput.Grace grace(
      Optional<ShiftSpec> shift, List<ReducedHours> reduced, LocalDate date) {
    int reducedMinutes =
        reduced.stream().filter(r -> r.covers(date)).mapToInt(ReducedHours::getMinutes).sum();
    return new DayInput.Grace(
        shift.map(ShiftSpec::lateGraceMinutes).orElse(0),
        shift.map(ShiftSpec::earlyLeaveGraceMinutes).orElse(0),
        reducedMinutes);
  }

  private Company company(UUID companyId, LocalDate from, LocalDate to) {
    List<ShiftAssignment> active = assignments.findActiveInCompany(companyId, from, to);
    Map<UUID, ShiftSpec> specs =
        shifts
            .findAllById(
                active.stream().map(ShiftAssignment::getShiftId).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(Shift::getId, Shift::toSpec));
    List<AssignmentRule> rules =
        active.stream()
            .map(a -> rule(a, specs.get(a.getShiftId())))
            .filter(Objects::nonNull)
            .toList();
    Set<LocalDate> holidayDates =
        holidays
            .findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(companyId, from, to)
            .stream()
            .map(Holiday::getHolidayDate)
            .collect(Collectors.toSet());
    Set<Integer> daysOff = Set.copyOf(organization.weeklyDaysOff(companyId).orElse(List.of()));
    return new Company(rules, holidayDates, daysOff);
  }

  private static AssignmentRule rule(ShiftAssignment a, ShiftSpec spec) {
    if (spec == null) {
      return null;
    }
    return a.getTargetType() == AssignmentTargetType.EMPLOYEE
        ? AssignmentRule.forEmployee(a.getEmployeeId(), spec, a.getFromDate(), a.getToDate())
        : AssignmentRule.forUnit(a.getUnitId(), spec, a.getFromDate(), a.getToDate());
  }

  /** What holds for every employee of the company in the month. */
  private record Company(
      List<AssignmentRule> rules, Set<LocalDate> holidays, Set<Integer> daysOff) {}

  /** One employee's punches, approved requests and reduced hours in the month. */
  private record Sources(
      List<AttendancePunch> punches, List<ApprovedRequest> requests, List<ReducedHours> reduced) {

    Map<LocalDate, List<LocalDateTime>> punchesByDay() {
      return punches.stream()
          .collect(
              Collectors.groupingBy(
                  AttendancePunch::getWorkDate,
                  Collectors.mapping(
                      p -> LocalDateTime.ofInstant(p.getPunchedAt(), ZONE), Collectors.toList())));
    }
  }
}
