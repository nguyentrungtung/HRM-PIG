package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.TimesheetDayEditRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.attendance.internal.service.timesheet.MonthInputs.EmployeeMonth;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.DayRow;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.Manual;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * HR sets a day of the draft by hand, with a reason, or drops that value (TASK-036 AC17). Every
 * change goes to the audit log.
 */
@Service
public class TimesheetDayEditor {

  private static final String ENTITY = "TIMESHEET_DAY";

  private final TimesheetRepository timesheets;
  private final TimesheetService service;
  private final TimesheetDayStore store;
  private final MonthInputs inputs;
  private final AttendanceRuleService rules;
  private final TimesheetViews views;
  private final AttendanceGuard guard;
  private final AuditFacade audit;
  private final Clock clock = Clock.systemUTC();

  @SuppressWarnings("PMD.ExcessiveParameterList")
  TimesheetDayEditor(
      TimesheetRepository timesheets,
      TimesheetService service,
      TimesheetDayStore store,
      MonthInputs inputs,
      AttendanceRuleService rules,
      TimesheetViews views,
      AttendanceGuard guard,
      AuditFacade audit) {
    this.timesheets = timesheets;
    this.service = service;
    this.store = store;
    this.inputs = inputs;
    this.rules = rules;
    this.views = views;
    this.guard = guard;
    this.audit = audit;
  }

  /** Sets {@code date} of {@code employeeId} by hand; kept through later recomputes. */
  @Transactional
  public TimesheetRowResponse edit(
      UUID companyId,
      YearMonth month,
      UUID employeeId,
      LocalDate date,
      TimesheetDayEditRequest request) {
    Target target = target(companyId, month, employeeId, date);
    DayInput day = target.day(date);
    TimesheetRule rule = rules.ruleOf(companyId);
    List<String> codes = request.codes();
    if (codes.size() != Math.max(1, day.sessions().size())
        || !codes.stream().allMatch(DayEvaluator::settable)) {
      throw new BusinessException(
          AttendanceErrorCode.TIMESHEET_DAY_INVALID,
          "One code per session expected: " + Math.max(1, day.sessions().size()));
    }
    int late = request.lateMinutes() == null ? 0 : request.lateMinutes();
    int early = request.earlyMinutes() == null ? 0 : request.earlyMinutes();
    Manual manual =
        new Manual(
            codes,
            late,
            early,
            request.reason().strip(),
            service.nameOf(target.caller()),
            clock.instant());
    DayResult result = DayEvaluator.manual(day, rule, codes, late, early);
    return save(target, date, result, manual, rule);
  }

  /** Drops the hand-set value of {@code date}: the day goes back to its computed value. */
  @Transactional
  public TimesheetRowResponse clear(
      UUID companyId, YearMonth month, UUID employeeId, LocalDate date) {
    Target target = target(companyId, month, employeeId, date);
    TimesheetRule rule = rules.ruleOf(companyId);
    DayResult result = DayEvaluator.evaluate(target.day(date), rule);
    return save(target, date, result, null, rule);
  }

  private TimesheetRowResponse save(
      Target target, LocalDate date, DayResult result, Manual manual, TimesheetRule rule) {
    UUID employeeId = target.month().employee().id();
    store.writeManual(
        target.timesheet(),
        new DayRow(employeeId, date, result, target.month().overtimeHours().get(date)),
        manual);
    List<StoredDay> days = store.days(target.timesheet().getId(), employeeId);
    UUID dayId = days.stream().filter(d -> d.date().equals(date)).findFirst().orElseThrow().id();
    audit.record(
        new AuditEntry(
            target.timesheet().getCompanyId(),
            new AuditEntry.Actor(target.caller().accountId(), target.caller().email()),
            AuditAction.UPDATE,
            ENTITY,
            dayId,
            manual == null ? List.of("manual") : List.of("manual", "symbol", "workUnits")));
    return views.row(
        target.month().employee(), views.unitName(target.month().employee()), days, rule);
  }

  private Target target(UUID companyId, YearMonth month, UUID employeeId, LocalDate date) {
    guard.checkTimesheetUpdate(companyId);
    CallerAccess caller = guard.caller();
    if (!YearMonth.from(date).equals(month)) {
      throw new BusinessException(
          AttendanceErrorCode.TIMESHEET_DAY_INVALID, "The day is not in the month");
    }
    Timesheet timesheet =
        timesheets
            .lockByCompanyIdAndMonth(companyId, month.atDay(1))
            .orElseThrow(() ->
                new BusinessException(
                    AttendanceErrorCode.TIMESHEET_NOT_FOUND, "Month not computed yet"));
    if (timesheet.getStatus() == Timesheet.Status.CLOSED) {
      throw new BusinessException(AttendanceErrorCode.TIMESHEET_CLOSED, "Bảng công tháng đã chốt");
    }
    EmployeeMonth employeeMonth =
        inputs
            .loadOne(companyId, month, employeeId)
            .orElseThrow(() ->
                new BusinessException(
                    AttendanceErrorCode.TIMESHEET_DAY_INVALID,
                    "The employee does not work in the month"));
    var employee = employeeMonth.employee();
    if (!caller.reaches(companyId, employee.unitId(), employee.accountId())) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Không có quyền");
    }
    return new Target(timesheet, employeeMonth, caller);
  }

  /** The draft, the employee's month and who is editing. */
  private record Target(Timesheet timesheet, EmployeeMonth month, CallerAccess caller) {

    DayInput day(LocalDate date) {
      return month.days().stream().filter(d -> d.date().equals(date)).findFirst().orElseThrow();
    }
  }
}
