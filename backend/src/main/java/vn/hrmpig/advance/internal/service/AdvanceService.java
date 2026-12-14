package vn.hrmpig.advance.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.advance.internal.dto.AdvanceDetailResponse;
import vn.hrmpig.advance.internal.dto.AdvanceVersionRequest;
import vn.hrmpig.advance.internal.dto.DisburseAdvanceRequest;
import vn.hrmpig.advance.internal.dto.SubmitAdvanceRequest;
import vn.hrmpig.advance.internal.dto.UnsettledSummaryResponse;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.advance.internal.repository.AdvanceRepository;
import vn.hrmpig.advance.internal.repository.AdvanceSettlementLineRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.WorkflowFacade;

/**
 * Core advance lifecycle: submit through workflow, react to decisions, cancel before disbursement,
 * and record disbursement (US-54, BR-45).
 */
@Service
public class AdvanceService {

  static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final String TEMPLATE_ADVANCE_PURCHASE = "ADVANCE_PURCHASE";
  private static final List<AdvanceStatus> UNSETTLED_STATUSES =
      List.of(AdvanceStatus.DISBURSED, AdvanceStatus.PENDING_CONFIRMATION);

  private final AdvanceRepository advances;
  private final AdvanceSettlementLineRepository lines;
  private final AdvanceSettingsService settings;
  private final AdvanceGuard guard;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final WorkflowFacade workflow;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AdvanceService(
      AdvanceRepository advances,
      AdvanceSettlementLineRepository lines,
      AdvanceSettingsService settings,
      AdvanceGuard guard,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      WorkflowFacade workflow,
      ApplicationEventPublisher events,
      Clock clock) {
    this.advances = advances;
    this.lines = lines;
    this.settings = settings;
    this.guard = guard;
    this.employees = employees;
    this.orgs = orgs;
    this.workflow = workflow;
    this.events = events;
    this.clock = clock;
  }

  /** Summarizes caller's unsettled advances to warn (without blocking) before submitting. */
  @Transactional(readOnly = true)
  public UnsettledSummaryResponse myUnsettledSummary(UUID companyId) {
    checkCompany(companyId);
    CallerAccess caller = guard.require(companyId, Action.CREATE);
    return employees
        .profileByAccount(caller.accountId())
        .filter(p -> p.companyId().equals(companyId))
        .map(p -> summarize(companyId, p.id()))
        .orElse(new UnsettledSummaryResponse(0, 0L));
  }

  /** Submits a new purchasing advance request and creates a linked workflow request. */
  @Transactional
  public AdvanceDetailResponse submit(UUID companyId, SubmitAdvanceRequest request) {
    checkCompany(companyId);
    CallerAccess caller = guard.require(companyId, Action.CREATE);
    EmployeeProfile submitter =
        employees
            .profileByAccount(caller.accountId())
            .filter(EmployeeProfile::working)
            .filter(p -> p.companyId().equals(companyId))
            .orElseThrow(() ->
                new BusinessException(
                    AdvanceErrorCode.ADVANCE_INVALID_EMPLOYEE,
                    "Not a working employee of the company"));

    String purpose = request.purpose().strip();
    Map<String, String> values =
        Map.of(
            "amount",
            String.valueOf(request.requestedAmount()),
            "category",
            request.category().displayName(),
            "purpose",
            purpose);
    WorkflowFacade.SubmittedRequest submitted =
        workflow.submitSystemRequest(
            companyId, caller.accountId(), TEMPLATE_ADVANCE_PURCHASE, values);

    UUID groupId = orgs.groupId();
    LocalDate today = today();
    long seq = advances.nextSequence(companyId, today.getYear(), groupId);
    String code = String.format(Locale.ROOT, "TU-%d-%04d", today.getYear(), seq);
    AdvanceStatus initialStatus =
        submitted.approvedImmediately()
            ? AdvanceStatus.PENDING_DISBURSEMENT
            : AdvanceStatus.PENDING_APPROVAL;

    Advance advance =
        new Advance(
            groupId,
            companyId,
            code,
            submitted.requestId(),
            new Advance.Submitter(
                submitter.id(), submitter.accountId(), submitter.unitId(), submitter.fullName()),
            new Advance.RequestDetails(
                request.category(),
                purpose,
                request.requestedAmount(),
                request.neededDate(),
                blankToNull(request.note())),
            initialStatus);
    Advance saved = advances.saveAndFlush(advance);
    if (initialStatus == AdvanceStatus.PENDING_DISBURSEMENT) {
      events.publishEvent(
          new AdvanceNotificationEvent(
              saved.getId(), companyId, AdvanceNotificationEvent.Kind.NEED_DISBURSEMENT));
    }
    return AdvanceMapper.toDetail(saved, today, List.of(), submitted.steps());
  }

  /** Cancels an advance before disbursement (submitter only, AC4). */
  @Transactional
  public AdvanceDetailResponse cancel(UUID id, AdvanceVersionRequest body) {
    CallerAccess caller = guard.caller();
    Advance advance = lockById(id);
    guard.checkSubmitter(caller, advance);
    if (body != null && body.version() != null) {
      StaleEdits.check(body.version(), advance.getVersion());
    }
    if (!AdvanceRules.canCancel(advance.getStatus())) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_CANNOT_CANCEL, "Cannot cancel after disbursement");
    }
    if (advance.getStatus() == AdvanceStatus.PENDING_APPROVAL) {
      workflow.cancelSystemRequest(advance.getWorkflowRequestId(), caller.accountId());
    }
    advance.markCancelled();
    return toDetail(advances.saveAndFlush(advance));
  }

  /** Records disbursement by company HR (`ADVANCES:UPDATE`, AC2). */
  @Transactional
  public AdvanceDetailResponse disburse(UUID id, DisburseAdvanceRequest request) {
    Advance advance = lockById(id);
    CallerAccess caller = guard.require(advance.getCompanyId(), Action.UPDATE);
    if (request.version() != null) {
      StaleEdits.check(request.version(), advance.getVersion());
    }
    if (!AdvanceRules.canDisburse(advance.getStatus())) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_STATE, "Advance is not awaiting disbursement");
    }
    int days = settings.settlementDaysFor(advance.getCompanyId());
    LocalDate dueDate = AdvanceRules.dueDate(request.disbursedDate(), days);
    advance.disburse(
        new Advance.Disbursement(
            request.amount(),
            request.disbursedDate(),
            request.method(),
            caller.accountId(),
            actorName(caller),
            blankToNull(request.note()),
            dueDate));
    Advance saved = advances.saveAndFlush(advance);
    events.publishEvent(
        new AdvanceNotificationEvent(
            saved.getId(), saved.getCompanyId(), AdvanceNotificationEvent.Kind.DISBURSED));
    return toDetail(saved);
  }

  /** Synchronizes advance state when the linked workflow request is decided or cancelled. */
  @Transactional
  public void handleWorkflowDecision(RequestDecided event) {
    advances
        .findForUpdateByWorkflowRequestId(event.requestId())
        .ifPresent(advance -> applyDecision(advance, event));
  }

  private void applyDecision(Advance advance, RequestDecided event) {
    if (event.outcome() == RequestDecided.Outcome.APPROVED
        && advance.getStatus() == AdvanceStatus.PENDING_APPROVAL) {
      advance.markApproved();
      advances.saveAndFlush(advance);
      events.publishEvent(
          new AdvanceNotificationEvent(
              advance.getId(),
              advance.getCompanyId(),
              AdvanceNotificationEvent.Kind.NEED_DISBURSEMENT));
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.REJECTED
        && advance.getStatus() == AdvanceStatus.PENDING_APPROVAL) {
      String reason =
          workflow
              .requestInfo(event.requestId())
              .map(WorkflowFacade.SystemRequestInfo::rejectionReason)
              .orElse(null);
      advance.markRejected(reason);
      advances.saveAndFlush(advance);
      return;
    }
    if (event.outcome() == RequestDecided.Outcome.CANCELLED
        && AdvanceRules.canCancel(advance.getStatus())) {
      advance.markCancelled();
      advances.saveAndFlush(advance);
    }
  }

  UnsettledSummaryResponse summarize(UUID companyId, UUID employeeId) {
    List<Advance> open =
        advances.findByCompanyIdAndSubmitterEmployeeIdAndStatusIn(
            companyId, employeeId, UNSETTLED_STATUSES);
    long total =
        open.stream()
            .mapToLong(a -> a.getDisbursedAmount() == null ? 0L : a.getDisbursedAmount())
            .sum();
    return new UnsettledSummaryResponse(open.size(), total);
  }

  Advance lockById(UUID id) {
    return advances
        .findForUpdateById(id)
        .orElseThrow(
            () -> new BusinessException(AdvanceErrorCode.ADVANCE_NOT_FOUND, "Advance not found"));
  }

  AdvanceDetailResponse toDetail(Advance advance) {
    List<WorkflowFacade.StepInfo> steps =
        workflow
            .requestInfo(advance.getWorkflowRequestId())
            .map(WorkflowFacade.SystemRequestInfo::steps)
            .orElse(List.of());
    return AdvanceMapper.toDetail(
        advance, today(), lines.findByAdvanceIdOrderByPositionAsc(advance.getId()), steps);
  }

  String actorName(CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  LocalDate today() {
    return clock.instant().atZone(VN_ZONE).toLocalDate();
  }

  private void checkCompany(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
