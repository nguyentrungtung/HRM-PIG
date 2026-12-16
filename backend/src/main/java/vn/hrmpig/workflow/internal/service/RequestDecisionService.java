package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.workflow.LeaveBalancePort;
import vn.hrmpig.workflow.PeriodLockPort;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.internal.dto.DecideRequestRequest;
import vn.hrmpig.workflow.internal.dto.RejectRequestRequest;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestApprover;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestStep;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.entity.StepState;
import vn.hrmpig.workflow.internal.repository.RequestRepository;

/**
 * Decides or cancels an open request (US-13 AC4, US-14 AC5–AC7). Locks the request row until commit
 * so concurrent approvals or a simultaneous cancel cannot both succeed.
 */
@Service
public class RequestDecisionService {

  private final RequestRepository requests;
  private final EmployeeFacade employees;
  private final LeaveBalancePort leaveBalance;
  private final WorkflowGuard guard;
  private final PeriodLockPort periodLock;
  private final DelegationResolver delegations;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  RequestDecisionService(
      RequestRepository requests,
      EmployeeFacade employees,
      LeaveBalancePort leaveBalance,
      WorkflowGuard guard,
      PeriodLockPort periodLock,
      DelegationResolver delegations,
      ApplicationEventPublisher events,
      Clock clock) {
    this.requests = requests;
    this.employees = employees;
    this.leaveBalance = leaveBalance;
    this.guard = guard;
    this.periodLock = periodLock;
    this.delegations = delegations;
    this.events = events;
    this.clock = clock;
  }

  /** Approves the current waiting step of {@code id}. */
  @Transactional
  public RequestResponse approve(UUID id, DecideRequestRequest body) {
    CallerAccess caller = guard.caller();
    return approveBy(
        id, body == null ? null : body.version(), caller.accountId(), deciderName(caller));
  }

  @Transactional
  RequestResponse approveBy(UUID id, Long version, UUID actorAccountId, String actorName) {
    Request request = lockOpen(id, version);
    int stepPos = requireAssignedApprover(request, actorAccountId);
    Instant now = clock.instant();

    request
        .getSteps()
        .get(stepPos - 1)
        .decide(StepState.APPROVED, actorAccountId, actorName, now, null);

    int nextPos = findNextWaiting(request, stepPos);
    BigDecimal remaining = null;
    if (nextPos > 0) {
      RequestStep nextStep = request.getSteps().get(nextPos - 1);
      nextStep.open(now);
      List<RequestApprover> original =
          request.getApprovers().stream().filter(a -> a.getPosition() == nextPos).toList();
      List<RequestApprover> resolved =
          delegations.resolveForOpenedStep(
              request.getCompanyId(),
              request.getSubmitterAccountId(),
              nextStep.isCompanyHr(),
              nextPos,
              original);
      request.replaceStepApprovers(nextPos, resolved);
      request.waitAt(nextPos);
      request.moveTo(RequestStatus.IN_REVIEW, now);
      Set<UUID> nextApprovers =
          resolved.stream()
              .map(RequestApprover::getAccountId)
              .collect(Collectors.toCollection(LinkedHashSet::new));
      events.publishEvent(
          new RequestDecided(
              request.getId(),
              request.getCompanyId(),
              request.getSubmitterAccountId(),
              RequestDecided.Outcome.STEP_APPROVED,
              Set.copyOf(nextApprovers)));
    } else {
      checkPeriodOpen(request);
      request.moveTo(RequestStatus.APPROVED, now);
      if (request.getTemplateCode() == RequestTypeTemplate.ANNUAL_LEAVE
          && request.getDays() != null) {
        int year = leaveYear(request);
        request.tookLeave(
            leaveBalance.deduct(
                request.getGroupId(),
                request.getCompanyId(),
                request.getSubmitterEmployeeId(),
                year,
                request.getDays()));
        remaining =
            leaveBalance.remaining(request.getCompanyId(), request.getSubmitterEmployeeId(), year);
      }
      events.publishEvent(
          new RequestDecided(
              request.getId(),
              request.getCompanyId(),
              request.getSubmitterAccountId(),
              RequestDecided.Outcome.APPROVED,
              Set.of()));
    }

    Request saved = requests.saveAndFlush(request);
    return RequestMapper.toResponse(saved, remaining);
  }

  /** Rejects the current waiting step of {@code id} with a mandatory reason (BR-11, AC6). */
  @Transactional
  public RequestResponse reject(UUID id, RejectRequestRequest body) {
    CallerAccess caller = guard.caller();
    return rejectBy(id, body.version(), caller.accountId(), deciderName(caller), body.reason());
  }

  @Transactional
  RequestResponse rejectBy(
      UUID id, Long version, UUID actorAccountId, String actorName, String reason) {
    Request request = lockOpen(id, version);
    int stepPos = requireAssignedApprover(request, actorAccountId);
    Instant now = clock.instant();

    request
        .getSteps()
        .get(stepPos - 1)
        .decide(StepState.REJECTED, actorAccountId, actorName, now, reason.strip());
    request.moveTo(RequestStatus.REJECTED, now);

    Request saved = requests.saveAndFlush(request);
    events.publishEvent(
        new RequestDecided(
            saved.getId(),
            saved.getCompanyId(),
            saved.getSubmitterAccountId(),
            RequestDecided.Outcome.REJECTED,
            Set.of()));
    return RequestMapper.toResponse(saved, null);
  }

  /** Cancels an open request by its submitter (AC4). */
  @Transactional
  public RequestResponse cancel(UUID id, DecideRequestRequest body) {
    CallerAccess caller = guard.caller();
    return cancelBy(id, body == null ? null : body.version(), caller.accountId());
  }

  @Transactional
  RequestResponse cancelBy(UUID id, Long version, UUID actorAccountId) {
    Request request =
        requests
            .findForUpdateById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Request not found"));
    if (!request.getSubmitterAccountId().equals(actorAccountId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Không có quyền");
    }
    if (!request.getStatus().open()) {
      throw new BusinessException(
          WorkflowErrorCode.REQUEST_CLOSED, "Request is already decided or cancelled");
    }
    if (version != null) {
      StaleEdits.check(version, request.getVersion());
    }
    request.moveTo(RequestStatus.CANCELLED, clock.instant());
    Request saved = requests.saveAndFlush(request);
    events.publishEvent(
        new RequestDecided(
            saved.getId(),
            saved.getCompanyId(),
            saved.getSubmitterAccountId(),
            RequestDecided.Outcome.CANCELLED,
            Set.of()));
    return RequestMapper.toResponse(saved, null);
  }

  /** Cancels an open system-linked request if still open (no-op when already decided). */
  @Transactional
  public void cancelSystem(UUID id, UUID actorAccountId) {
    requests
        .findForUpdateById(id)
        .ifPresent(r -> {
          if (r.getSubmitterAccountId().equals(actorAccountId) && r.getStatus().open()) {
            r.moveTo(RequestStatus.CANCELLED, clock.instant());
            requests.saveAndFlush(r);
          }
        });
  }

  private Request lockOpen(UUID id, Long expectedVersion) {
    Request request =
        requests
            .findForUpdateById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Request not found"));
    if (!request.getStatus().open()) {
      throw new BusinessException(
          WorkflowErrorCode.REQUEST_CLOSED, "Request is already decided or cancelled");
    }
    if (expectedVersion != null) {
      StaleEdits.check(expectedVersion, request.getVersion());
    }
    return request;
  }

  private static int requireAssignedApprover(Request request, UUID actorAccountId) {
    Integer current = request.getCurrentStep();
    if (current == null) {
      throw new BusinessException(WorkflowErrorCode.REQUEST_CLOSED, "Request has no open step");
    }
    boolean assigned =
        request.getApprovers().stream()
            .anyMatch(a -> a.getPosition() == current && a.getAccountId().equals(actorAccountId));
    if (!assigned) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Không có quyền");
    }
    return current;
  }

  private static int findNextWaiting(Request request, int afterPosition) {
    var steps = request.getSteps();
    for (int i = afterPosition; i < steps.size(); i++) {
      if (steps.get(i).getState() == StepState.WAITING) {
        return i + 1;
      }
    }
    return 0;
  }

  /**
   * The final approval changes the timesheet and the leave balance, so it waits until HR reopens a
   * closed month (TASK-036 AC34). Earlier steps and a rejection stay allowed.
   */
  private void checkPeriodOpen(Request request) {
    LocalDate from = request.getFromDate();
    if (from == null) {
      return;
    }
    LocalDate to = request.getToDate() == null ? from : request.getToDate();
    if (periodLock.locked(request.getCompanyId(), from, to)) {
      throw new BusinessException(
          WorkflowErrorCode.PERIOD_LOCKED, "Kỳ công đã chốt, vui lòng liên hệ HR");
    }
  }

  private String deciderName(CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  private static int leaveYear(Request request) {
    return request.getFromDate() != null
        ? request.getFromDate().getYear()
        : LocalDate.ofInstant(request.getSubmittedAt(), ZoneOffset.UTC).getYear();
  }
}
