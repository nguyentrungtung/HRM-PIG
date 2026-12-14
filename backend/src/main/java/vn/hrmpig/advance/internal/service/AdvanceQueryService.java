package vn.hrmpig.advance.internal.service;

import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.advance.internal.dto.AdvanceDetailResponse;
import vn.hrmpig.advance.internal.dto.AdvanceFilter;
import vn.hrmpig.advance.internal.dto.AdvanceSummaryResponse;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.advance.internal.repository.AdvanceRepository;
import vn.hrmpig.advance.internal.repository.AdvanceSettlementLineRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.workflow.WorkflowFacade;

/** Read queries for purchasing advances (US-54, US-55, AC13, AC14). */
@Service
@Transactional(readOnly = true)
public class AdvanceQueryService {

  private final AdvanceRepository advances;
  private final AdvanceSettlementLineRepository lines;
  private final AdvanceGuard guard;
  private final OrganizationFacade orgs;
  private final WorkflowFacade workflow;
  private final Clock clock;

  AdvanceQueryService(
      AdvanceRepository advances,
      AdvanceSettlementLineRepository lines,
      AdvanceGuard guard,
      OrganizationFacade orgs,
      WorkflowFacade workflow,
      Clock clock) {
    this.advances = advances;
    this.lines = lines;
    this.guard = guard;
    this.orgs = orgs;
    this.workflow = workflow;
    this.clock = clock;
  }

  /** Lists advances visible to the caller in {@code companyId}, filtered by data scope. */
  public PageResponse<AdvanceSummaryResponse> list(
      UUID companyId, AdvanceFilter filter, int page, int size) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    if (page < 0 || size < 1 || size > PageResponse.MAX_SIZE) {
      throw new BusinessException(
          AdvanceErrorCode.ADVANCE_INVALID_PAGE,
          "page >= 0 and 1 <= size <= " + PageResponse.MAX_SIZE);
    }
    LocalDate today = clock.instant().atZone(AdvanceService.VN_ZONE).toLocalDate();
    Page<Advance> found =
        advances.findAll(
            matching(companyId, filter, caller),
            PageRequest.of(page, size, Sort.by("createdAt").descending()));
    return PageResponse.from(found.map(a -> AdvanceMapper.toSummary(a, today)));
  }

  /** Loads full advance details if caller is submitter, assigned approver, or in scope. */
  public AdvanceDetailResponse get(UUID id) {
    CallerAccess caller = guard.caller();
    Advance advance =
        advances
            .findById(id)
            .orElseThrow(() ->
                new BusinessException(AdvanceErrorCode.ADVANCE_NOT_FOUND, "Advance not found"));
    WorkflowFacade.SystemRequestInfo reqInfo =
        workflow.requestInfo(advance.getWorkflowRequestId()).orElse(null);
    boolean isApprover = isAssignedApprover(caller, reqInfo);
    guard.checkView(caller, advance, isApprover);
    LocalDate today = clock.instant().atZone(AdvanceService.VN_ZONE).toLocalDate();
    return AdvanceMapper.toDetail(
        advance,
        today,
        lines.findByAdvanceIdOrderByPositionAsc(advance.getId()),
        reqInfo == null ? List.of() : reqInfo.steps());
  }

  private static boolean isAssignedApprover(
      CallerAccess caller, WorkflowFacade.SystemRequestInfo reqInfo) {
    if (reqInfo == null) {
      return false;
    }
    return reqInfo.steps().stream().anyMatch(s -> s.approverNames().contains(caller.email()));
  }

  private static Specification<Advance> matching(
      UUID companyId, AdvanceFilter f, CallerAccess caller) {
    return (root, query, cb) -> {
      List<Predicate> where = new ArrayList<>();
      where.add(cb.equal(root.get("companyId"), companyId));
      addScopePredicate(companyId, caller, root, cb, where);
      addFilterPredicates(f, root, cb, where);
      return cb.and(where.toArray(Predicate[]::new));
    };
  }

  private static void addScopePredicate(
      UUID companyId,
      CallerAccess caller,
      jakarta.persistence.criteria.Root<Advance> root,
      jakarta.persistence.criteria.CriteriaBuilder cb,
      List<Predicate> where) {
    if (caller.systemAdmin() || caller.scope().wholeGroup()) {
      return;
    }
    DataScope.CompanyReach reach = caller.scope().companies().get(companyId);
    if (reach == null) {
      where.add(cb.disjunction());
      return;
    }
    if (reach.wholeCompany()) {
      return;
    }
    Set<UUID> units = reach.unitIds();
    if (!units.isEmpty() && reach.self()) {
      where.add(
          cb.or(
              root.get("submitterUnitId").in(units),
              cb.equal(root.get("submitterAccountId"), caller.accountId())));
    } else if (!units.isEmpty()) {
      where.add(root.get("submitterUnitId").in(units));
    } else {
      where.add(cb.equal(root.get("submitterAccountId"), caller.accountId()));
    }
  }

  private static void addFilterPredicates(
      AdvanceFilter f,
      jakarta.persistence.criteria.Root<Advance> root,
      jakarta.persistence.criteria.CriteriaBuilder cb,
      List<Predicate> where) {
    if (f.unsettledOnly()) {
      where.add(root.get("status").in(AdvanceStatus.DISBURSED, AdvanceStatus.PENDING_CONFIRMATION));
    } else if (f.status() != null) {
      where.add(cb.equal(root.get("status"), f.status()));
    }
    if (f.category() != null) {
      where.add(cb.equal(root.get("category"), f.category()));
    }
    if (f.submitterEmployeeId() != null) {
      where.add(cb.equal(root.get("submitterEmployeeId"), f.submitterEmployeeId()));
    }
    if (f.fromDate() != null) {
      Instant from = f.fromDate().atStartOfDay(AdvanceService.VN_ZONE).toInstant();
      where.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
    }
    if (f.toDate() != null) {
      Instant to = f.toDate().plusDays(1).atStartOfDay(AdvanceService.VN_ZONE).toInstant();
      where.add(cb.lessThan(root.get("createdAt"), to));
    }
    if (f.q() != null && !f.q().isBlank()) {
      String like =
          "%"
              + f.q()
                  .trim()
                  .toLowerCase(Locale.ROOT)
                  .replace("\\", "\\\\")
                  .replace("%", "\\%")
                  .replace("_", "\\_")
              + "%";
      where.add(
          cb.or(
              cb.like(cb.lower(root.get("code")), like, '\\'),
              cb.like(cb.lower(root.get("purpose")), like, '\\'),
              cb.like(cb.lower(root.get("submitterName")), like, '\\')));
    }
  }
}
