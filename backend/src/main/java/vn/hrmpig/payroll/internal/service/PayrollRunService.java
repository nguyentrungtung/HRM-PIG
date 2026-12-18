package vn.hrmpig.payroll.internal.service;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.ClosedMonthTimesheet;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.PayrollRunClosed;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.CreatePayrollRunRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.ReopenRunRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.RunActionRequest;
import vn.hrmpig.payroll.internal.entity.PayrollCalcStatus;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.PayrollRun.RunConfigRef;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.WorkflowFacade;

/**
 * Orchestrates the monthly payroll run lifecycle: create, recalculate, submit/withdraw via
 * workflow, approve/reject callbacks, close (publishing payslips), and reopen with mandatory reason
 * (US-34, US-35, UC-20, BR-29, BR-30).
 */
@Service
public class PayrollRunService {

  static final String ENTITY_RUN = "PAYROLL_RUN";
  static final String ENTITY_PAYSLIP = "PAYSLIP";
  private static final String TEMPLATE_PAYROLL_RUN = "PAYROLL_RUN";
  private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");
  private static final List<String> PAYSLIP_VIEW_FIELDS =
      List.of("grossAmount", "insuranceAmount", "pitAmount", "netAmount");

  private final PayrollRunRepository runs;
  private final PayslipRepository payslips;
  private final PayrollGuard guard;
  private final OrganizationFacade organizations;
  private final AttendanceFacade attendance;
  private final EmployeeFacade employees;
  private final WorkflowFacade workflow;
  private final AuditFacade audit;
  private final PayrollConfigBuilder configBuilder;
  private final PayrollCalculationWorker worker;
  private final ApplicationEventPublisher events;
  private final JsonMapper json;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PayrollRunService(
      PayrollRunRepository runs,
      PayslipRepository payslips,
      PayrollGuard guard,
      OrganizationFacade organizations,
      AttendanceFacade attendance,
      EmployeeFacade employees,
      WorkflowFacade workflow,
      AuditFacade audit,
      PayrollConfigBuilder configBuilder,
      PayrollCalculationWorker worker,
      ApplicationEventPublisher events,
      JsonMapper json,
      Clock clock) {
    this.runs = runs;
    this.payslips = payslips;
    this.guard = guard;
    this.organizations = organizations;
    this.attendance = attendance;
    this.employees = employees;
    this.workflow = workflow;
    this.audit = audit;
    this.configBuilder = configBuilder;
    this.worker = worker;
    this.events = events;
    this.json = json;
    this.clock = clock;
  }

  /** Lists all payroll runs of {@code companyId} newest month first. */
  @Transactional(readOnly = true)
  public List<PayrollRunSummaryResponse> list(UUID companyId) {
    guard.requireCompanySensitive(companyId, Action.VIEW);
    return runs.findByCompanyIdOrderByMonthDesc(companyId).stream()
        .map(PayrollRunMapper::toSummary)
        .toList();
  }

  /** Reads full detail and workflow approval timeline of one payroll run. */
  @Transactional(readOnly = true)
  public PayrollRunDetailResponse get(UUID companyId, UUID runId) {
    guard.requireCompanySensitive(companyId, Action.VIEW);
    PayrollRun run = findRun(companyId, runId);
    return PayrollRunMapper.toDetail(run, loadSteps(run.getWorkflowRequestId()));
  }

  /** Searches paginated payslips inside {@code runId} and logs {@code VIEW_SENSITIVE}. */
  @Transactional
  public PageResponse<PayslipSummaryResponse> listPayslips(
      UUID companyId, UUID runId, String query, int page, int size) {
    CallerAccess caller = guard.requireCompanySensitive(companyId, Action.VIEW);
    findRun(companyId, runId);
    String pattern =
        query == null || query.isBlank()
            ? null
            : "%" + query.strip().toLowerCase(Locale.ROOT) + "%";
    Page<Payslip> found =
        payslips.searchInRun(
            runId, pattern, PageRequest.of(Math.max(0, page), clampPageSize(size)));
    recordAudit(
        companyId, caller, AuditAction.VIEW_SENSITIVE, ENTITY_RUN, runId, PAYSLIP_VIEW_FIELDS);
    return PageResponse.from(found.map(PayrollRunMapper::toPayslipSummary));
  }

  /** Reads one employee's full payslip breakdown for HR review and logs {@code VIEW_SENSITIVE}. */
  @Transactional
  public PayslipDetailResponse getPayslip(UUID companyId, UUID runId, UUID payslipId) {
    CallerAccess caller = guard.requireCompanySensitive(companyId, Action.VIEW);
    PayrollRun run = findRun(companyId, runId);
    Payslip slip =
        payslips
            .findByIdAndPayRunIdAndCompanyId(payslipId, runId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.PAYSLIP_NOT_FOUND, "Payslip not found"));
    recordAudit(
        companyId,
        caller,
        AuditAction.VIEW_SENSITIVE,
        ENTITY_PAYSLIP,
        payslipId,
        PAYSLIP_VIEW_FIELDS);
    return PayrollRunMapper.toPayslipDetail(run, slip, json);
  }

  /**
   * Creates a new {@code DRAFT} payroll run from a closed timesheet and queues calculation (AC1,
   * AC2).
   */
  @Transactional
  public PayrollRunDetailResponse create(UUID companyId, CreatePayrollRunRequest request) {
    CallerAccess caller = guard.requireCompanySensitive(companyId, Action.CREATE);
    YearMonth month = YearMonth.parse(request.month());
    organizations.lockCompany(companyId);
    if (runs.existsByCompanyIdAndMonth(companyId, month.atDay(1))) {
      throw new BusinessException(
          PayrollErrorCode.RUN_ALREADY_EXISTS, "Payroll run already exists for " + month);
    }
    ClosedMonthTimesheet closed = requireClosedTimesheet(companyId, month);
    RunConfigRef config =
        configBuilder.buildAndValidate(
            companyId, month, closed.timesheetId(), closed.versionNumber());
    UUID groupId = organizations.groupId();
    PayrollRun saved = runs.saveAndFlush(new PayrollRun(groupId, companyId, month, config));
    recordAudit(
        companyId,
        caller,
        AuditAction.CREATE,
        ENTITY_RUN,
        saved.getId(),
        List.of("month", "timesheetVersion", "formulaVersion"));
    worker.enqueueAfterCommit(groupId, companyId, saved.getId(), saved.getCalcGeneration());
    return PayrollRunMapper.toDetail(saved, List.of());
  }

  /** Triggers an asynchronous full recalculation of a {@code DRAFT} payroll run. */
  @Transactional
  public PayrollRunDetailResponse recalculate(
      UUID companyId, UUID runId, RunActionRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.UPDATE);
    PayrollRun run = lockRun(companyId, runId);
    checkVersion(request == null ? null : request.version(), run);
    requireStatus(run, PayrollRunStatus.DRAFT, "Only DRAFT payroll runs can be recalculated");
    if (run.getCalcStatus() == PayrollCalcStatus.CALCULATING) {
      throw new BusinessException(
          PayrollErrorCode.RUN_CALCULATING, "Payroll run calculation is already in progress");
    }
    ClosedMonthTimesheet closed = requireClosedTimesheet(companyId, run.getMonth());
    RunConfigRef config =
        configBuilder.buildAndValidate(
            companyId, run.getMonth(), closed.timesheetId(), closed.versionNumber());
    int generation = run.queueRecalculation(config);
    PayrollRun saved = runs.saveAndFlush(run);
    recordAudit(
        companyId,
        caller,
        AuditAction.UPDATE,
        ENTITY_RUN,
        saved.getId(),
        List.of("calcGeneration", "timesheetVersion", "formulaVersion"));
    worker.enqueueAfterCommit(saved.getGroupId(), companyId, saved.getId(), generation);
    return PayrollRunMapper.toDetail(saved, loadSteps(saved.getWorkflowRequestId()));
  }

  /** Submits a ready {@code DRAFT} payroll run to the {@code PAYROLL_RUN} approval route (AC4). */
  @Transactional
  public PayrollRunDetailResponse submit(UUID companyId, UUID runId, RunActionRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.UPDATE);
    PayrollRun run = lockRun(companyId, runId);
    checkVersion(request == null ? null : request.version(), run);
    validateSubmittable(companyId, run);
    WorkflowFacade.SubmittedRequest submitted =
        workflow.submitSystemRequest(
            companyId,
            caller.accountId(),
            TEMPLATE_PAYROLL_RUN,
            Map.of(
                "month", MONTH_LABEL.format(run.getMonth()),
                "employee_count", Integer.toString(run.getTotalEmployees()),
                "total_gross", Long.toString(run.getTotalGross()),
                "total_net", Long.toString(run.getTotalNet())));
    if (submitted.approvedImmediately()) {
      throw new BusinessException(
          PayrollErrorCode.APPROVAL_ROUTE_NOT_CONFIGURED,
          "Approval route for PAYROLL_RUN must have at least one active approval step");
    }
    run.markSubmitted(
        submitted.requestId(), caller.accountId(), actorName(caller), clock.instant());
    PayrollRun saved = runs.saveAndFlush(run);
    recordAudit(
        companyId,
        caller,
        AuditAction.UPDATE,
        ENTITY_RUN,
        saved.getId(),
        List.of("status", "workflowRequestId"));
    return PayrollRunMapper.toDetail(saved, submitted.steps());
  }

  private void validateSubmittable(UUID companyId, PayrollRun run) {
    requireStatus(run, PayrollRunStatus.DRAFT, "Only DRAFT payroll runs can be submitted");
    if (run.getCalcStatus() != PayrollCalcStatus.READY) {
      throw new BusinessException(
          PayrollErrorCode.RUN_NOT_READY, "Payroll run calculation is not ready");
    }
    if (run.getTotalEmployees() <= 0) {
      throw new BusinessException(
          PayrollErrorCode.RUN_EMPTY, "Cannot submit a payroll run with zero employees");
    }
    if (!workflow.hasConfiguredRoute(companyId, TEMPLATE_PAYROLL_RUN)) {
      throw new BusinessException(
          PayrollErrorCode.APPROVAL_ROUTE_NOT_CONFIGURED,
          "Approval route for PAYROLL_RUN is not configured");
    }
  }

  /** Withdraws a {@code PENDING_APPROVAL} payroll run back to {@code DRAFT}. */
  @Transactional
  public PayrollRunDetailResponse withdraw(UUID companyId, UUID runId, RunActionRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.UPDATE);
    PayrollRun run = lockRun(companyId, runId);
    checkVersion(request == null ? null : request.version(), run);
    requireStatus(
        run, PayrollRunStatus.PENDING_APPROVAL, "Only PENDING_APPROVAL runs can be withdrawn");
    if (run.getWorkflowRequestId() != null && run.getSubmittedByAccountId() != null) {
      workflow.cancelSystemRequest(run.getWorkflowRequestId(), run.getSubmittedByAccountId());
    }
    run.returnToDraft(null);
    PayrollRun saved = runs.saveAndFlush(run);
    recordAudit(
        companyId, caller, AuditAction.UPDATE, ENTITY_RUN, saved.getId(), List.of("status"));
    return PayrollRunMapper.toDetail(saved, loadSteps(saved.getWorkflowRequestId()));
  }

  /**
   * Closes an {@code APPROVED} payroll run, publishing payslips and emitting {@link
   * PayrollRunClosed} (AC5, AC10).
   */
  @Transactional
  public PayrollRunDetailResponse close(UUID companyId, UUID runId, RunActionRequest request) {
    CallerAccess caller = guard.requireCompanySensitive(companyId, Action.APPROVE);
    PayrollRun run = lockRun(companyId, runId);
    checkVersion(request == null ? null : request.version(), run);
    requireStatus(run, PayrollRunStatus.APPROVED, "Only APPROVED payroll runs can be closed");
    run.markClosed(caller.accountId(), actorName(caller), clock.instant());
    PayrollRun saved = runs.saveAndFlush(run);
    recordAudit(
        companyId,
        caller,
        AuditAction.UPDATE,
        ENTITY_RUN,
        saved.getId(),
        List.of("status", "closedAt"));
    events.publishEvent(
        new PayrollRunClosed(saved.getId(), companyId, saved.getMonth().toString()));
    return PayrollRunMapper.toDetail(saved, loadSteps(saved.getWorkflowRequestId()));
  }

  /**
   * Reopens a {@code CLOSED} payroll run back to {@code DRAFT}; reason is mandatory (AC6, BR-29).
   */
  @Transactional
  public PayrollRunDetailResponse reopen(UUID companyId, UUID runId, ReopenRunRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.APPROVE);
    String reason = request == null || request.reason() == null ? "" : request.reason().strip();
    if (reason.isEmpty()) {
      throw new BusinessException(
          PayrollErrorCode.REOPEN_REASON_REQUIRED, "A reason is required to reopen a closed run");
    }
    PayrollRun run = lockRun(companyId, runId);
    checkVersion(request.version(), run);
    requireStatus(run, PayrollRunStatus.CLOSED, "Only CLOSED payroll runs can be reopened");
    run.markReopened(reason, actorName(caller), clock.instant());
    PayrollRun saved = runs.saveAndFlush(run);
    recordAudit(
        companyId,
        caller,
        AuditAction.UPDATE,
        ENTITY_RUN,
        saved.getId(),
        List.of("status", "lastReopenReason"));
    return PayrollRunMapper.toDetail(saved, List.of());
  }

  /** Synchronizes payroll run state on {@link RequestDecided} outbox callbacks (AC4, AC7). */
  @Transactional
  public void handleWorkflowDecision(RequestDecided event) {
    runs.lockByWorkflowRequestId(event.requestId())
        .ifPresent(run -> applyWorkflowDecision(run, event));
  }

  private void applyWorkflowDecision(PayrollRun run, RequestDecided event) {
    if (run.getStatus() != PayrollRunStatus.PENDING_APPROVAL) {
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.APPROVED) {
      run.markApproved(clock.instant());
      runs.saveAndFlush(run);
      recordSystemAudit(run.getCompanyId(), run.getId(), List.of("status", "approvedAt"));
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.REJECTED) {
      String reason =
          workflow
              .requestInfo(event.requestId())
              .map(WorkflowFacade.SystemRequestInfo::rejectionReason)
              .orElse(null);
      run.returnToDraft(reason);
      runs.saveAndFlush(run);
      recordSystemAudit(run.getCompanyId(), run.getId(), List.of("status", "lastRejectionReason"));
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.CANCELLED) {
      run.returnToDraft(null);
      runs.saveAndFlush(run);
    }
  }

  private ClosedMonthTimesheet requireClosedTimesheet(UUID companyId, YearMonth month) {
    return attendance
        .closedMonthSummaries(companyId, month)
        .orElseThrow(() ->
            new BusinessException(
                PayrollErrorCode.TIMESHEET_NOT_CLOSED,
                "Timesheet must be closed before creating or recalculating payroll for " + month,
                Map.of("month", month.toString())));
  }

  private PayrollRun findRun(UUID companyId, UUID runId) {
    return runs.findByIdAndCompanyId(runId, companyId)
        .orElseThrow(
            () -> new BusinessException(PayrollErrorCode.RUN_NOT_FOUND, "Payroll run not found"));
  }

  private PayrollRun lockRun(UUID companyId, UUID runId) {
    return runs.lockByIdAndCompanyId(runId, companyId)
        .orElseThrow(
            () -> new BusinessException(PayrollErrorCode.RUN_NOT_FOUND, "Payroll run not found"));
  }

  private List<WorkflowFacade.StepInfo> loadSteps(UUID requestId) {
    if (requestId == null) {
      return List.of();
    }
    return workflow
        .requestInfo(requestId)
        .map(WorkflowFacade.SystemRequestInfo::steps)
        .orElse(List.of());
  }

  private String actorName(CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  private void recordAudit(
      UUID companyId,
      CallerAccess caller,
      AuditAction action,
      String entityType,
      UUID entityId,
      List<String> fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            entityType,
            entityId,
            fields));
  }

  private void recordSystemAudit(UUID companyId, UUID runId, List<String> fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(null, "system"),
            AuditAction.UPDATE,
            ENTITY_RUN,
            runId,
            fields));
  }

  private static void checkVersion(Long expectedVersion, PayrollRun run) {
    if (expectedVersion != null) {
      StaleEdits.check(expectedVersion, run.getVersion());
    }
  }

  private static void requireStatus(PayrollRun run, PayrollRunStatus expected, String message) {
    if (run.getStatus() != expected) {
      throw new BusinessException(PayrollErrorCode.RUN_INVALID_STATE, message);
    }
  }

  private static int clampPageSize(int size) {
    if (size <= 0) {
      return 20;
    }
    return Math.min(size, PageResponse.MAX_SIZE);
  }
}
