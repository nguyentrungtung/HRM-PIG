package vn.hrmpig.workflow.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.workflow.internal.entity.Delegation;
import vn.hrmpig.workflow.internal.entity.RequestApprover;
import vn.hrmpig.workflow.internal.repository.DelegationRepository;

/**
 * Applies active approval delegations when a step opens or is previewed (US-15, BR-12). Company HR
 * pool steps and delegations pointing back to the submitter are skipped.
 */
@Component
class DelegationResolver {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final DelegationRepository delegations;
  private final EmployeeFacade employees;
  private final Clock clock;

  DelegationResolver(DelegationRepository delegations, EmployeeFacade employees, Clock clock) {
    this.delegations = delegations;
    this.employees = employees;
    this.clock = clock;
  }

  /** Resolved approver with optional original delegator provenance. */
  record ResolvedApprover(
      UUID accountId,
      UUID employeeId,
      String name,
      UUID delegatedFromAccountId,
      String delegatedFromName) {}

  List<ResolvedApprover> apply(
      UUID companyId,
      UUID submitterAccountId,
      boolean companyHr,
      List<ApproverResolver.Approver> base) {
    if (companyHr || base.isEmpty()) {
      return base.stream()
          .map(a -> new ResolvedApprover(a.accountId(), a.employeeId(), a.name(), null, null))
          .toList();
    }
    Map<UUID, Delegation> activeByDelegator = loadActiveMap(companyId, base);
    List<ResolvedApprover> result = new ArrayList<>(base.size());
    for (ApproverResolver.Approver approver : base) {
      Delegation delegation = activeByDelegator.get(approver.accountId());
      Optional<EmployeeProfile> target = resolveTarget(companyId, submitterAccountId, delegation);
      if (target.isPresent()) {
        EmployeeProfile p = target.get();
        result.add(
            new ResolvedApprover(
                p.accountId(),
                p.id(),
                p.fullName(),
                delegation.getDelegatorAccountId(),
                delegation.getDelegatorName()));
      } else {
        result.add(
            new ResolvedApprover(
                approver.accountId(), approver.employeeId(), approver.name(), null, null));
      }
    }
    return List.copyOf(result);
  }

  List<RequestApprover> resolveForOpenedStep(
      UUID companyId,
      UUID submitterAccountId,
      boolean companyHr,
      int position,
      List<RequestApprover> existing) {
    if (companyHr || existing.isEmpty()) {
      return existing;
    }
    List<ApproverResolver.Approver> base =
        existing.stream()
            .map(a ->
                new ApproverResolver.Approver(a.getAccountId(), a.getEmployeeId(), a.getName()))
            .toList();
    return apply(companyId, submitterAccountId, false, base).stream()
        .map(a ->
            new RequestApprover(
                position,
                a.accountId(),
                a.employeeId(),
                a.name(),
                a.delegatedFromAccountId(),
                a.delegatedFromName()))
        .toList();
  }

  private Map<UUID, Delegation> loadActiveMap(
      UUID companyId, List<ApproverResolver.Approver> base) {
    Set<UUID> accountIds =
        base.stream().map(ApproverResolver.Approver::accountId).collect(Collectors.toSet());
    if (accountIds.isEmpty()) {
      return Map.of();
    }
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    Map<UUID, Delegation> map = new LinkedHashMap<>();
    for (Delegation d : delegations.findActiveOnDate(companyId, accountIds, today)) {
      map.putIfAbsent(d.getDelegatorAccountId(), d);
    }
    return map;
  }

  private Optional<EmployeeProfile> resolveTarget(
      UUID companyId, UUID submitterAccountId, Delegation delegation) {
    if (delegation == null) {
      return Optional.empty();
    }
    return employees
        .profile(delegation.getDelegateEmployeeId())
        .filter(EmployeeProfile::working)
        .filter(p -> companyId.equals(p.companyId()))
        .filter(p -> p.accountId() != null)
        .filter(p -> !p.accountId().equals(submitterAccountId));
  }
}
