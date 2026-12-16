package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.attendance.internal.service.timesheet.MonthInputs.EmployeeMonth;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.DayRow;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetViews.Header;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/**
 * The monthly draft timesheet (TASK-036 §3 E): read it, compute it again, and try a rule on it
 * without saving (AC21).
 */
@Service
public class TimesheetService {

  private final TimesheetRepository timesheets;
  private final TimesheetDayStore store;
  private final MonthInputs inputs;
  private final AttendanceRuleService rules;
  private final TimesheetViews views;
  private final AttendanceGuard guard;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  TimesheetService(
      TimesheetRepository timesheets,
      TimesheetDayStore store,
      MonthInputs inputs,
      AttendanceRuleService rules,
      TimesheetViews views,
      AttendanceGuard guard,
      EmployeeFacade employees,
      OrganizationFacade organization,
      Clock clock) {
    this.timesheets = timesheets;
    this.store = store;
    this.inputs = inputs;
    this.rules = rules;
    this.views = views;
    this.guard = guard;
    this.employees = employees;
    this.organization = organization;
    this.clock = clock;
  }

  /** The timesheet of {@code month}, limited to the caller's data scope (AC30). */
  @Transactional(readOnly = true)
  public TimesheetResponse get(UUID companyId, YearMonth month) {
    guard.checkTimesheetView(companyId);
    Timesheet timesheet = find(companyId, month);
    return views.view(
        header(timesheet), rules.ruleOf(companyId), store.days(timesheet.getId()), guard.caller());
  }

  /**
   * The caller's own line of {@code month} in their company (AC19): every employee may read it, a
   * draft as well (shown "Tạm tính").
   */
  @Transactional(readOnly = true)
  public TimesheetResponse mine(YearMonth month) {
    EmployeeProfile me =
        employees
            .profileByAccount(guard.caller().accountId())
            .orElseThrow(() ->
                new BusinessException(
                    AttendanceErrorCode.EMPLOYEE_NOT_LINKED,
                    "Account is not linked to an employee record"));
    Timesheet timesheet = find(me.companyId(), month);
    return views.only(
        header(timesheet),
        rules.ruleOf(me.companyId()),
        store.days(timesheet.getId(), me.id()),
        me.id());
  }

  /** The timesheet of {@code month}; 404 when it was never computed. */
  Timesheet find(UUID companyId, YearMonth month) {
    return timesheets
        .findByCompanyIdAndMonth(companyId, month.atDay(1))
        .orElseThrow(() ->
            new BusinessException(
                AttendanceErrorCode.TIMESHEET_NOT_FOUND, "Month not computed yet"));
  }

  /**
   * Computes the draft of {@code month} again from punches, shifts and approved requests; days HR
   * set by hand keep their codes (AC17). Creates the draft the first time.
   */
  @Transactional
  public TimesheetResponse recompute(UUID companyId, YearMonth month) {
    guard.checkTimesheetUpdate(companyId);
    CallerAccess caller = guard.caller();
    Timesheet timesheet = openDraft(companyId, month);
    TimesheetRule rule = rules.ruleOf(companyId);
    compute(timesheet, rule, nameOf(caller));
    return views.view(header(timesheet), rule, store.days(timesheet.getId()), caller);
  }

  /**
   * Computes the locked draft {@code timesheet} again, keeping what HR set on it; returns the
   * inputs of every employee for further use (closing).
   */
  List<EmployeeMonth> compute(Timesheet timesheet, TimesheetRule rule, String byName) {
    Map<UUID, List<StoredDay>> stored =
        store.days(timesheet.getId()).stream()
            .collect(Collectors.groupingBy(StoredDay::employeeId));
    List<EmployeeMonth> months = inputs.load(timesheet.getCompanyId(), timesheet.getMonth());
    Set<UUID> staff = new HashSet<>();
    List<DayRow> rows = new ArrayList<>();
    for (EmployeeMonth m : months) {
      staff.add(m.employee().id());
      rows.addAll(
          MonthCalculator.rows(
              m, rule, TimesheetViews.byDate(stored.getOrDefault(m.employee().id(), List.of()))));
    }
    store.write(timesheet, staff, rows);
    timesheet.computed(clock.instant(), byName);
    timesheets.saveAndFlush(timesheet);
    return months;
  }

  /**
   * "Tính thử" (AC21): {@code month} under the rule in {@code request}; nothing is saved and the
   * draft stays as it is.
   */
  @Transactional(readOnly = true)
  public TimesheetResponse preview(UUID companyId, YearMonth month, AttendanceRuleRequest request) {
    guard.checkTimesheetView(companyId);
    TimesheetRule rule = rules.unsaved(companyId, request);
    List<DayRow> rows = new ArrayList<>();
    for (EmployeeMonth m : inputs.load(companyId, month)) {
      rows.addAll(MonthCalculator.rows(m, rule, Map.of()));
    }
    return views.view(
        new Header(companyId, month, "PREVIEW", null, null, null, null, 0),
        rule,
        TimesheetViews.unsaved(rows),
        guard.caller());
  }

  /**
   * Computes one employee again in every draft of the company, after a request of theirs was
   * approved or revoked (AC15, AC36). Runs as system work: no permission check.
   */
  @Transactional
  public void recomputeEmployee(UUID companyId, UUID employeeId) {
    TimesheetRule rule = rules.ruleOf(companyId);
    for (Timesheet draft :
        timesheets.findByCompanyIdAndStatusOrderByMonthAsc(companyId, Timesheet.Status.DRAFT)) {
      Timesheet locked =
          timesheets.lockByCompanyIdAndMonth(companyId, draft.getMonth().atDay(1)).orElseThrow();
      if (locked.getStatus() != Timesheet.Status.DRAFT) {
        continue; // closed while we waited for the lock: a closed month is never rewritten
      }
      inputs
          .loadOne(companyId, locked.getMonth(), employeeId)
          .ifPresent(m ->
              store.write(
                  locked,
                  Set.of(employeeId),
                  MonthCalculator.rows(
                      m, rule, TimesheetViews.byDate(store.days(locked.getId(), employeeId)))));
    }
  }

  /** Locks the draft of {@code month}, creating it when missing; refuses a closed month. */
  Timesheet openDraft(UUID companyId, YearMonth month) {
    timesheets.acquireMonthLock("att_timesheet:" + companyId + ":" + month);
    Timesheet timesheet =
        timesheets
            .lockByCompanyIdAndMonth(companyId, month.atDay(1))
            .orElseGet(() ->
                timesheets.saveAndFlush(new Timesheet(organization.groupId(), companyId, month)));
    if (timesheet.getStatus() == Timesheet.Status.CLOSED) {
      throw new BusinessException(AttendanceErrorCode.TIMESHEET_CLOSED, "Bảng công tháng đã chốt");
    }
    return timesheet;
  }

  /** The caller's name, or e-mail when they have no employee record. */
  String nameOf(CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  static Header header(Timesheet t) {
    return new Header(
        t.getCompanyId(),
        t.getMonth(),
        t.getStatus().name(),
        t.getComputedAt(),
        t.getComputedByName(),
        t.getClosedAt(),
        t.getClosedByName(),
        t.getVersions());
  }
}
