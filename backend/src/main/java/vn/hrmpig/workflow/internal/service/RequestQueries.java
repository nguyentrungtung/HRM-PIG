package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.workflow.LeaveBalancePort;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.RequestSummaryResponse;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.DelegationRepository;
import vn.hrmpig.workflow.internal.repository.RequestRepository;

/** Read endpoints for requests (US-13, US-14). */
@Service
@Transactional(readOnly = true)
public class RequestQueries {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final RequestRepository requests;
  private final DelegationRepository delegations;
  private final LeaveBalancePort leaveBalance;
  private final OrganizationFacade organization;
  private final WorkflowGuard guard;
  private final Clock clock;

  RequestQueries(
      RequestRepository requests,
      DelegationRepository delegations,
      LeaveBalancePort leaveBalance,
      OrganizationFacade organization,
      WorkflowGuard guard,
      Clock clock) {
    this.requests = requests;
    this.delegations = delegations;
    this.leaveBalance = leaveBalance;
    this.organization = organization;
    this.guard = guard;
    this.clock = clock;
  }

  /** Requests sent by the caller in {@code companyId}. */
  public PageResponse<RequestSummaryResponse> mine(
      UUID companyId, String statusFilter, int page, int size) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    RequestStatus status = parseStatus(statusFilter);
    Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size));
    Page<Request> found =
        status == null
            ? requests.findByCompanyIdAndSubmitterAccountIdOrderBySubmittedAtDesc(
                companyId, caller.accountId(), pageable)
            : requests.findByCompanyIdAndSubmitterAccountIdAndStatusOrderBySubmittedAtDesc(
                companyId, caller.accountId(), status, pageable);
    return PageResponse.from(found.map(r -> RequestMapper.toSummary(r, null)));
  }

  private static RequestStatus parseStatus(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return RequestStatus.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, "Invalid status: " + raw);
    }
  }

  /** Open requests waiting for the caller at their current step in {@code companyId}. */
  public PageResponse<RequestSummaryResponse> pendingApproval(UUID companyId, int page, int size) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    if (!guard.canApprove(companyId)
        && !delegations.existsActiveForDelegate(
            companyId, caller.accountId(), LocalDate.now(clock.withZone(VN_ZONE)))
        && !requests.existsWaitingFor(companyId, caller.accountId())) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to approve requests");
    }
    Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size));
    Page<Request> found = requests.findWaitingFor(companyId, caller.accountId(), pageable);
    return PageResponse.from(found.map(r -> RequestMapper.toSummary(r, remainingLeave(r))));
  }

  /** One request; readable by its submitter, any of its approvers, or {@code REQUESTS:VIEW}. */
  public RequestResponse get(UUID id) {
    CallerAccess caller = guard.caller();
    Request request =
        requests
            .findById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Request not found"));
    boolean isSubmitter = request.getSubmitterAccountId().equals(caller.accountId());
    boolean isApprover =
        request.getApprovers().stream().anyMatch(a -> a.getAccountId().equals(caller.accountId()));
    boolean canViewByScope =
        guard.canViewRequests(request.getCompanyId())
            && caller.reaches(
                request.getCompanyId(),
                request.getSubmitterUnitId(),
                request.getSubmitterAccountId());
    if (!isSubmitter && !isApprover && !canViewByScope) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view this request");
    }
    return RequestMapper.toResponse(request, remainingLeave(request));
  }

  private BigDecimal remainingLeave(Request request) {
    if (request.getTemplateCode() != RequestTypeTemplate.ANNUAL_LEAVE) {
      return null;
    }
    int year =
        request.getFromDate() != null
            ? request.getFromDate().getYear()
            : LocalDate.ofInstant(request.getSubmittedAt(), ZoneOffset.UTC).getYear();
    return leaveBalance.remaining(request.getCompanyId(), request.getSubmitterEmployeeId(), year);
  }

  private static int clampSize(int size) {
    if (size <= 0) {
      return 20;
    }
    return Math.min(size, PageResponse.MAX_SIZE);
  }
}
