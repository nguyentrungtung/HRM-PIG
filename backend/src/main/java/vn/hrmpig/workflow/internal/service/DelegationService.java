package vn.hrmpig.workflow.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.workflow.internal.dto.CreateDelegationRequest;
import vn.hrmpig.workflow.internal.dto.DelegationListResponse;
import vn.hrmpig.workflow.internal.dto.DelegationResponse;
import vn.hrmpig.workflow.internal.entity.Delegation;
import vn.hrmpig.workflow.internal.entity.DelegationStatus;
import vn.hrmpig.workflow.internal.repository.DelegationRepository;

/** Manages approval delegations (US-15, BR-12). */
@Service
public class DelegationService {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final DelegationRepository delegations;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final WorkflowGuard guard;
  private final Clock clock;

  DelegationService(
      DelegationRepository delegations,
      EmployeeFacade employees,
      OrganizationFacade organization,
      WorkflowGuard guard,
      Clock clock) {
    this.delegations = delegations;
    this.employees = employees;
    this.organization = organization;
    this.guard = guard;
    this.clock = clock;
  }

  /** Lists delegations created by or assigned to the caller in {@code companyId}. */
  @Transactional(readOnly = true)
  public DelegationListResponse list(UUID companyId) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    List<DelegationResponse> given =
        delegations
            .findByCompanyIdAndDelegatorAccountIdOrderByFromDateDescCreatedAtDesc(
                companyId, caller.accountId())
            .stream()
            .map(DelegationService::toResponse)
            .toList();
    List<DelegationResponse> received =
        delegations
            .findByCompanyIdAndDelegateAccountIdOrderByFromDateDescCreatedAtDesc(
                companyId, caller.accountId())
            .stream()
            .map(DelegationService::toResponse)
            .toList();
    return new DelegationListResponse(given, received);
  }

  /** Creates a new approval delegation after checking dates, overlap and chain rules. */
  @Transactional
  public DelegationResponse create(UUID companyId, CreateDelegationRequest body) {
    final CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    if (!guard.canApprove(companyId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to delegate approvals");
    }
    validateDates(body.fromDate(), body.toDate());
    EmployeeProfile delegator = requireWorkingEmployee(companyId, caller.accountId());
    if (body.delegateEmployeeId().equals(delegator.id())) {
      throw new BusinessException(
          WorkflowErrorCode.DELEGATION_SELF, "Cannot delegate approvals to yourself");
    }
    EmployeeProfile delegate = requireDelegate(companyId, body.delegateEmployeeId());

    if (!organization.lockCompany(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    checkNoOverlapOrChain(companyId, delegator.accountId(), delegate.accountId(), body);

    Delegation saved =
        delegations.saveAndFlush(
            new Delegation(
                organization.groupId(),
                companyId,
                new Delegation.Party(delegator.accountId(), delegator.id(), delegator.fullName()),
                new Delegation.Party(delegate.accountId(), delegate.id(), delegate.fullName()),
                body.fromDate(),
                body.toDate()));
    return toResponse(saved);
  }

  private void checkNoOverlapOrChain(
      UUID companyId,
      UUID delegatorAccountId,
      UUID delegateAccountId,
      CreateDelegationRequest body) {
    if (delegations.existsOverlap(companyId, delegatorAccountId, body.fromDate(), body.toDate())) {
      throw new BusinessException(
          WorkflowErrorCode.DELEGATION_OVERLAP,
          "You already have an active delegation overlapping this period");
    }
    boolean incomingChain =
        delegations.existsChainIncoming(
            companyId, delegatorAccountId, body.fromDate(), body.toDate());
    boolean outgoingChain =
        delegations.existsChainOutgoing(
            companyId, delegateAccountId, body.fromDate(), body.toDate());
    if (incomingChain || outgoingChain) {
      throw new BusinessException(
          WorkflowErrorCode.DELEGATION_CHAIN, "Chained approval delegations are not allowed");
    }
  }

  /** Revokes an active delegation created by the caller. */
  @Transactional
  public DelegationResponse revoke(UUID id) {
    CallerAccess caller = guard.caller();
    Delegation delegation =
        delegations
            .findById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Delegation not found"));
    if (!delegation.getDelegatorAccountId().equals(caller.accountId())) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Only the delegator may revoke this delegation");
    }
    if (delegation.getStatus() == DelegationStatus.REVOKED) {
      throw new BusinessException(
          WorkflowErrorCode.DELEGATION_ALREADY_REVOKED, "Delegation is already revoked");
    }
    delegation.revoke(clock.instant());
    return toResponse(delegations.saveAndFlush(delegation));
  }

  private void validateDates(LocalDate fromDate, LocalDate toDate) {
    if (toDate.isBefore(fromDate)) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "End date must not be before start date");
    }
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    if (toDate.isBefore(today)) {
      throw new BusinessException(
          WorkflowErrorCode.DELEGATION_PAST_DATE, "End date must not be in the past");
    }
  }

  private EmployeeProfile requireWorkingEmployee(UUID companyId, UUID accountId) {
    return employees
        .profileByAccount(accountId)
        .filter(EmployeeProfile::working)
        .filter(p -> companyId.equals(p.companyId()))
        .orElseThrow(() ->
            new BusinessException(
                WorkflowErrorCode.INVALID_EMPLOYEE,
                "Caller is not a working employee of the company"));
  }

  private EmployeeProfile requireDelegate(UUID companyId, UUID employeeId) {
    return employees
        .profile(employeeId)
        .filter(EmployeeProfile::working)
        .filter(p -> companyId.equals(p.companyId()))
        .filter(p -> p.accountId() != null)
        .orElseThrow(() ->
            new BusinessException(
                WorkflowErrorCode.DELEGATION_INVALID_DELEGATE,
                "Delegate must be a working employee with a login account in the same company"));
  }

  private static DelegationResponse toResponse(Delegation d) {
    return new DelegationResponse(
        d.getId(),
        d.getDelegatorAccountId(),
        d.getDelegatorEmployeeId(),
        d.getDelegatorName(),
        d.getDelegateAccountId(),
        d.getDelegateEmployeeId(),
        d.getDelegateName(),
        d.getFromDate(),
        d.getToDate(),
        d.getStatus(),
        d.getRevokedAt(),
        d.getCreatedAt());
  }
}
