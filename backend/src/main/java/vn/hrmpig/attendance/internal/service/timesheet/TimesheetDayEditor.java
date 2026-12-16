package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.Manual;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.workflow.LeaveBalancePort;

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
  private final LeaveBalancePort balances;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  TimesheetDayEditor(
      TimesheetRepository timesheets,
      TimesheetService service,
      TimesheetDayStore store,
      MonthInputs inputs,
      AttendanceRuleService rules,
      TimesheetViews views,
      AttendanceGuard guard,
      AuditFacade audit,
      LeaveBalancePort balances,
      Clock clock) {
    this.timesheets = timesheets;
    this.service = service;
    this.store = store;
    this.inputs = inputs;
    this.rules = rules;
    this.views = views;
    this.guard = guard;
    this.audit = audit;
    this.balances = balances;
    this.clock = clock;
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
    int sessions = Math.max(1, day.sessions().size());
    // one code for the whole day applies to every session of it
    List<String> codes =
        request.codes().size() == 1
            ? Collections.nCopies(sessions, request.codes().get(0))
            : request.codes();
    if (codes.size() != sessions || !codes.stream().allMatch(DayEvaluator::settable)) {
      throw new BusinessException(
          AttendanceErrorCode.TIMESHEET_DAY_INVALID,
          "One code for the day or one per session expected: " + sessions);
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
    return save(target, date, manual, rule);
  }

  /** Drops the hand-set value of {@code date}: the day goes back to its computed value. */
  @Transactional
  public TimesheetRowResponse clear(
      UUID companyId, YearMonth month, UUID employeeId, LocalDate date) {
    Target target = target(companyId, month, employeeId, date);
    TimesheetRule rule = rules.ruleOf(companyId);
    return save(target, date, null, rule);
  }

  /**
   * Ticks or unticks "Áp dụng phép" on {@code date} (AC18): its sessions with neither work nor an
   * approved absence become annual leave, taken from the balance when the month is closed.
   */
  @Transactional
  public TimesheetRowResponse applyLeave(
      UUID companyId, YearMonth month, UUID employeeId, LocalDate date, boolean apply) {
    Target target = target(companyId, month, employeeId, date);
    TimesheetRule rule = rules.ruleOf(companyId);
    UUID timesheetId = target.timesheet().getId();
    List<StoredDay> stored = store.days(timesheetId, employeeId);
    StoredDay before = stored.stream().filter(d -> d.date().equals(date)).findFirst().orElse(null);
    if (apply) {
      DayInput day = target.day(date);
      if (before != null && before.manual() != null
          || MonthCalculator.leaveUnits(day, rule).signum() == 0) {
        throw new BusinessException(
            AttendanceErrorCode.TIMESHEET_DAY_INVALID, "Nothing on the day to cover with leave");
      }
      BigDecimal wanted =
          target.month().days().stream()
              .filter(d -> d.date().equals(date) || ticked(stored, d.date()))
              .map(d -> MonthCalculator.leaveUnits(d, rule))
              .reduce(BigDecimal.ZERO, BigDecimal::add);
      BigDecimal remaining = balances.remaining(companyId, employeeId, month.getYear());
      if (wanted.compareTo(remaining) > 0) {
        throw new BusinessException(
            AttendanceErrorCode.LEAVE_NOT_ENOUGH,
            "Không đủ ngày phép năm: còn " + remaining.stripTrailingZeros().toPlainString(),
            Map.of("remaining", remaining, "wanted", wanted));
      }
    }
    store.write(
        target.timesheet(),
        null,
        List.of(MonthCalculator.row(target.month(), target.day(date), rule, null, apply)));
    store.markApplyLeave(timesheetId, employeeId, date, apply);
    return result(target, date, List.of("applyLeave"), rule);
  }

  private static boolean ticked(List<StoredDay> stored, LocalDate date) {
    return stored.stream().anyMatch(d -> d.date().equals(date) && d.applyLeave());
  }

  private TimesheetRowResponse save(
      Target target, LocalDate date, Manual manual, TimesheetRule rule) {
    UUID employeeId = target.month().employee().id();
    StoredDay before =
        store.days(target.timesheet().getId(), employeeId).stream()
            .filter(d -> d.date().equals(date))
            .findFirst()
            .orElse(null);
    store.writeManual(
        target.timesheet(),
        MonthCalculator.row(
            target.month(),
            target.day(date),
            rule,
            manual,
            before != null && before.applyLeave() && manual == null),
        manual);
    if (manual != null && before != null && before.applyLeave()) {
      store.markApplyLeave(target.timesheet().getId(), employeeId, date, false);
    }
    return result(
        target,
        date,
        manual == null ? List.of("manual") : List.of("manual", "symbol", "workUnits"),
        rule);
  }

  private TimesheetRowResponse result(
      Target target, LocalDate date, List<String> fields, TimesheetRule rule) {
    UUID employeeId = target.month().employee().id();
    List<StoredDay> days = store.days(target.timesheet().getId(), employeeId);
    UUID dayId = days.stream().filter(d -> d.date().equals(date)).findFirst().orElseThrow().id();
    audit.record(
        new AuditEntry(
            target.timesheet().getCompanyId(),
            new AuditEntry.Actor(target.caller().accountId(), target.caller().email()),
            AuditAction.UPDATE,
            ENTITY,
            dayId,
            fields));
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
