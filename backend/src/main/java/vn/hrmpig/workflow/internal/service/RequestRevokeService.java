package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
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
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.RevokeRequestRequest;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.RequestRepository;

/**
 * HR takes back an approved request with a reason (TASK-036 AC36): annual leave comes back to the
 * balance and the timesheet recomputes. Refused once the period of its days is closed.
 */
@Service
public class RequestRevokeService {

  private final RequestRepository requests;
  private final EmployeeFacade employees;
  private final LeaveBalancePort leaveBalance;
  private final PeriodLockPort periodLock;
  private final WorkflowGuard guard;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  RequestRevokeService(
      RequestRepository requests,
      EmployeeFacade employees,
      LeaveBalancePort leaveBalance,
      PeriodLockPort periodLock,
      WorkflowGuard guard,
      ApplicationEventPublisher events,
      Clock clock) {
    this.requests = requests;
    this.employees = employees;
    this.leaveBalance = leaveBalance;
    this.periodLock = periodLock;
    this.guard = guard;
    this.events = events;
    this.clock = clock;
  }

  /** Revokes the approved request {@code id}; the reason is kept on the request. */
  @Transactional
  public RequestResponse revoke(UUID id, RevokeRequestRequest body) {
    CallerAccess caller = guard.caller();
    Request request =
        requests
            .findForUpdateById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Request not found"));
    guard.checkRevoke(request.getCompanyId());
    if (!caller.reaches(
        request.getCompanyId(), request.getSubmitterUnitId(), request.getSubmitterAccountId())) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Request is outside your data scope");
    }
    checkRevocable(request, body.version());
    request.revoke(body.reason().strip(), deciderName(caller), clock.instant());
    BigDecimal remaining = refundLeave(request);
    Request saved = requests.saveAndFlush(request);
    events.publishEvent(
        new RequestDecided(
            saved.getId(),
            saved.getCompanyId(),
            saved.getSubmitterAccountId(),
            RequestDecided.Outcome.REVOKED,
            Set.of()));
    return RequestMapper.toResponse(saved, remaining);
  }

  private BigDecimal refundLeave(Request request) {
    if (request.getTemplateCode() != RequestTypeTemplate.ANNUAL_LEAVE
        || request.getDays() == null) {
      return null;
    }
    int year =
        request.getFromDate() != null
            ? request.getFromDate().getYear()
            : LocalDate.ofInstant(request.getSubmittedAt(), ZoneOffset.UTC).getYear();
    leaveBalance.refund(
        request.getGroupId(),
        request.getCompanyId(),
        request.getSubmitterEmployeeId(),
        year,
        request.getDays(),
        request.getLeaveFromCarryOver());
    return leaveBalance.remaining(request.getCompanyId(), request.getSubmitterEmployeeId(), year);
  }

  private void checkRevocable(Request request, Long version) {
    if (request.getStatus() != RequestStatus.APPROVED) {
      throw new BusinessException(
          WorkflowErrorCode.REQUEST_NOT_APPROVED, "Only an approved request can be revoked");
    }
    if (request.getTemplateCode() != null && request.getTemplateCode().systemOnly()) {
      throw new BusinessException(
          WorkflowErrorCode.SYSTEM_MANAGED_TYPE, "Revoke it from the module that owns it");
    }
    if (version != null) {
      StaleEdits.check(version, request.getVersion());
    }
    checkPeriodOpen(request);
  }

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
}
