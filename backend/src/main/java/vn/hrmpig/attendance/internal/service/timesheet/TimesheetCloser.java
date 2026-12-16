package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.TimesheetCloseRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetReopenRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetVersionResponse;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.repository.TimesheetRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.attendance.internal.service.timesheet.MonthInputs.EmployeeMonth;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.workflow.LeaveBalancePort;
import vn.hrmpig.workflow.WorkflowFacade;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequest;

/**
 * Closes the month and opens it again (TASK-036 AC3, AC18, AC32, AC34). Closing computes the month
 * a last time, takes the days ticked "Áp dụng phép" off the annual-leave balance and keeps the
 * whole sheet as a version; reopening gives those days back.
 */
@Service
public class TimesheetCloser {

  private static final String ENTITY = "TIMESHEET";

  private final TimesheetRepository timesheets;
  private final TimesheetService service;
  private final TimesheetDayStore store;
  private final TimesheetVersionStore versions;
  private final AttendanceRuleService rules;
  private final TimesheetViews views;
  private final AttendanceGuard guard;
  private final AuditFacade audit;
  private final WorkflowFacade workflow;
  private final LeaveBalancePort balances;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  TimesheetCloser(
      TimesheetRepository timesheets,
      TimesheetService service,
      TimesheetDayStore store,
      TimesheetVersionStore versions,
      AttendanceRuleService rules,
      TimesheetViews views,
      AttendanceGuard guard,
      AuditFacade audit,
      WorkflowFacade workflow,
      LeaveBalancePort balances,
      Clock clock) {
    this.timesheets = timesheets;
    this.service = service;
    this.store = store;
    this.versions = versions;
    this.rules = rules;
    this.views = views;
    this.guard = guard;
    this.audit = audit;
    this.workflow = workflow;
    this.balances = balances;
    this.clock = clock;
  }

  /** Closes {@code month}: official and read only from now on. */
  @Transactional
  public TimesheetResponse close(UUID companyId, YearMonth month, TimesheetCloseRequest request) {
    guard.checkTimesheetUpdate(companyId);
    CallerAccess caller = guard.caller();
    Timesheet timesheet = locked(companyId, month);
    if (timesheet.getStatus() == Timesheet.Status.CLOSED) {
      throw new BusinessException(AttendanceErrorCode.TIMESHEET_CLOSED, "Bảng công tháng đã chốt");
    }
    String reason = checkPending(companyId, month, request);
    TimesheetRule rule = rules.ruleOf(companyId);
    String byName = service.nameOf(caller);
    List<EmployeeMonth> months = service.compute(timesheet, rule, byName);
    takeLeave(timesheet, rule, months);
    int number = timesheet.close(clock.instant(), byName);
    timesheets.saveAndFlush(timesheet);
    List<StoredDay> days = store.days(timesheet.getId());
    versions.add(
        timesheet, number, reason, views.viewAll(TimesheetService.header(timesheet), rule, days));
    record(timesheet, caller, reason == null ? List.of("status") : List.of("status", "reason"));
    return views.view(TimesheetService.header(timesheet), rule, days, caller);
  }

  /** Opens the closed {@code month} again; the reason is required (AC3). */
  @Transactional
  public TimesheetResponse reopen(UUID companyId, YearMonth month, TimesheetReopenRequest request) {
    guard.checkTimesheetUpdate(companyId);
    CallerAccess caller = guard.caller();
    Timesheet timesheet = locked(companyId, month);
    if (timesheet.getStatus() != Timesheet.Status.CLOSED) {
      throw new BusinessException(
          AttendanceErrorCode.TIMESHEET_NOT_CLOSED, "Bảng công tháng chưa chốt");
    }
    giveLeaveBack(timesheet);
    Instant now = clock.instant();
    versions.reopened(
        timesheet.getId(),
        timesheet.getVersions(),
        now,
        service.nameOf(caller),
        request.reason().strip());
    timesheet.reopen();
    timesheets.saveAndFlush(timesheet);
    record(timesheet, caller, List.of("status", "reason"));
    return views.view(
        TimesheetService.header(timesheet),
        rules.ruleOf(companyId),
        store.days(timesheet.getId()),
        caller);
  }

  /** The versions of {@code month}, newest first. */
  @Transactional(readOnly = true)
  public List<TimesheetVersionResponse> versions(UUID companyId, YearMonth month) {
    guard.checkTimesheetView(companyId);
    return versions.list(found(companyId, month).getId());
  }

  /** Version {@code number} of {@code month}, limited to the caller's data scope. */
  @Transactional(readOnly = true)
  public TimesheetVersionResponse version(UUID companyId, YearMonth month, int number) {
    guard.checkTimesheetView(companyId);
    TimesheetVersionResponse version =
        versions
            .get(found(companyId, month).getId(), number)
            .orElseThrow(() ->
                new BusinessException(AttendanceErrorCode.TIMESHEET_NOT_FOUND, "No such version"));
    return new TimesheetVersionResponse(
        version.number(),
        version.closedAt(),
        version.closedByName(),
        version.closeReason(),
        version.reopenedAt(),
        version.reopenedByName(),
        version.reopenReason(),
        views.limit(version.sheet(), guard.caller()));
  }

  /**
   * Refuses to close while requests on days of the month still wait (AC34), unless forced with a
   * reason; returns that reason, or null.
   */
  private String checkPending(UUID companyId, YearMonth month, TimesheetCloseRequest request) {
    boolean force = request != null && Boolean.TRUE.equals(request.force());
    String reason = reason(request);
    if (force && reason == null) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Nhập lý do để vẫn chốt khi còn đơn chờ duyệt");
    }
    List<PendingRequest> pending =
        workflow.pendingRequests(companyId, month.atDay(1), month.atEndOfMonth());
    if (pending.isEmpty() || force) {
      return pending.isEmpty() ? null : reason;
    }
    List<Map<String, Object>> listed = pending.stream().map(TimesheetCloser::listed).toList();
    throw new BusinessException(
        AttendanceErrorCode.TIMESHEET_PENDING_REQUESTS,
        "Còn " + pending.size() + " đơn chờ duyệt có ngày trong kỳ",
        Map.of("pendingRequests", listed));
  }

  private static String reason(TimesheetCloseRequest request) {
    String reason = request == null ? null : request.reason();
    return reason == null || reason.isBlank() ? null : reason.strip();
  }

  private static Map<String, Object> listed(PendingRequest p) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("requestId", p.requestId());
    m.put("employeeId", p.employeeId());
    m.put("submitterName", p.submitterName());
    m.put("typeName", p.typeName());
    m.put("fromDate", p.from());
    m.put("toDate", p.to());
    return m;
  }

  /** Takes the days ticked "Áp dụng phép" off each employee's balance (AC18). */
  private void takeLeave(Timesheet timesheet, TimesheetRule rule, List<EmployeeMonth> months) {
    Map<UUID, Map<LocalDate, StoredDay>> ticked =
        store.days(timesheet.getId()).stream()
            .filter(d -> d.applyLeave() && d.manual() == null)
            .collect(
                Collectors.groupingBy(
                    StoredDay::employeeId, Collectors.toMap(StoredDay::date, d -> d)));
    int year = timesheet.getMonth().getYear();
    for (EmployeeMonth m : months) {
      Map<LocalDate, StoredDay> days = ticked.get(m.employee().id());
      if (days == null) {
        continue;
      }
      Map<UUID, BigDecimal> units = tickedUnits(m, days, rule);
      BigDecimal total = units.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
      if (total.signum() == 0) {
        continue;
      }
      BigDecimal remaining = balances.remaining(timesheet.getCompanyId(), m.employee().id(), year);
      if (total.compareTo(remaining) > 0) {
        throw new BusinessException(
            AttendanceErrorCode.LEAVE_NOT_ENOUGH,
            m.employee().fullName() + " không đủ ngày phép năm cho các ngày \"Áp dụng phép\"",
            Map.of("employeeId", m.employee().id(), "remaining", remaining, "wanted", total));
      }
      BigDecimal fromCarry =
          balances.deduct(
              timesheet.getGroupId(), timesheet.getCompanyId(), m.employee().id(), year, total);
      markApplied(units, fromCarry == null ? BigDecimal.ZERO : fromCarry);
    }
  }

  /** Leave units of each ticked day of one employee, by stored day id. */
  private static Map<UUID, BigDecimal> tickedUnits(
      EmployeeMonth m, Map<LocalDate, StoredDay> days, TimesheetRule rule) {
    Map<UUID, BigDecimal> units = new HashMap<>();
    for (DayInput day : m.days()) {
      StoredDay stored = days.get(day.date());
      if (stored != null) {
        units.put(stored.id(), MonthCalculator.leaveUnits(day, rule));
      }
    }
    return units;
  }

  /**
   * Records the days taken on each ticked day, spreading the carry-over part over them so reopening
   * gives back the same split.
   */
  private void markApplied(Map<UUID, BigDecimal> units, BigDecimal fromCarry) {
    BigDecimal carryLeft = fromCarry;
    for (Map.Entry<UUID, BigDecimal> day : units.entrySet()) {
      BigDecimal carry = carryLeft.min(day.getValue());
      store.markLeaveApplied(day.getKey(), day.getValue(), carry);
      carryLeft = carryLeft.subtract(carry);
    }
  }

  /** Gives back what closing took for "Áp dụng phép" (AC18). */
  private void giveLeaveBack(Timesheet timesheet) {
    int year = timesheet.getMonth().getYear();
    Map<UUID, List<StoredDay>> applied =
        store.days(timesheet.getId()).stream()
            .filter(d -> d.leaveApplied() != null && d.leaveApplied().signum() > 0)
            .collect(Collectors.groupingBy(StoredDay::employeeId));
    Map<UUID, BigDecimal> carry = store.carryApplied(timesheet.getId());
    applied.forEach((employeeId, days) -> {
      BigDecimal total =
          days.stream().map(StoredDay::leaveApplied).reduce(BigDecimal.ZERO, BigDecimal::add);
      balances.refund(
          timesheet.getGroupId(),
          timesheet.getCompanyId(),
          employeeId,
          year,
          total,
          carry.getOrDefault(employeeId, BigDecimal.ZERO));
      days.forEach(d -> store.markLeaveApplied(d.id(), BigDecimal.ZERO, BigDecimal.ZERO));
    });
  }

  private void record(Timesheet timesheet, CallerAccess caller, List<String> fields) {
    audit.record(
        new AuditEntry(
            timesheet.getCompanyId(),
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.UPDATE,
            ENTITY,
            timesheet.getId(),
            fields));
  }

  private Timesheet locked(UUID companyId, YearMonth month) {
    return timesheets
        .lockByCompanyIdAndMonth(companyId, month.atDay(1))
        .orElseThrow(() ->
            new BusinessException(
                AttendanceErrorCode.TIMESHEET_NOT_FOUND, "Month not computed yet"));
  }

  private Timesheet found(UUID companyId, YearMonth month) {
    return timesheets
        .findByCompanyIdAndMonth(companyId, month.atDay(1))
        .orElseThrow(() ->
            new BusinessException(
                AttendanceErrorCode.TIMESHEET_NOT_FOUND, "Month not computed yet"));
  }
}
